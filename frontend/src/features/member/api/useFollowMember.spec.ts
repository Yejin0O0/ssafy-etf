import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, QueryObserver, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { defineComponent } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth'
import { communityKeys } from '@/features/community'
import { changeFollow } from './memberApi'
import { useFollowMember } from './useFollowMember'

vi.mock('./memberApi', () => ({ changeFollow: vi.fn<typeof changeFollow>() }))

type FollowResult = Awaited<ReturnType<typeof changeFollow>>
type Detail = { id: number; authorMemberId: number | null; authorFollowing: boolean | null }

// 글 상세처럼 팔로우 상태를 담은 조회 하나를 버튼이 보여 준다
const detailKey = communityKeys.detail(42)

function deferred() {
  let resolve!: (value: FollowResult) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<FollowResult>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

function setup({ loggedIn = true } = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  if (loggedIn) useAuthStore().setAccessToken('test-access')
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  queryClient.setQueryData<Detail>(detailKey, { id: 42, authorMemberId: 7, authorFollowing: false })
  // 버튼이 보여 주는 글. 같은 화면이 다른 글로 바뀌는 경우를 재현한다
  const shown = { key: detailKey as readonly unknown[] }
  let api!: ReturnType<typeof useFollowMember<Detail>>
  const wrapper = mount(
    defineComponent({
      setup() {
        api = useFollowMember<Detail>({
          queryKey: () => shown.key,
          apply: (old, result) => ({ ...old, authorFollowing: result.following }),
        })
        return () => null
      },
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
  const detail = () => queryClient.getQueryData<Detail>(detailKey)
  return { api, wrapper, queryClient, detail, shown }
}

describe('useFollowMember (MVP-C18)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('응답 전에는 상태를 바꾸지 않고, 성공하면 서버가 돌려준 상태로 바꾼다', async () => {
    const request = deferred()
    vi.mocked(changeFollow).mockReturnValue(request.promise)
    const { api, wrapper, detail } = setup()

    api.toggleFollow(7, false)
    await flushPromises()
    expect(changeFollow).toHaveBeenCalledWith(7, true)
    expect(api.follow.isPending.value).toBe(true)
    expect(detail()?.authorFollowing).toBe(false)

    request.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(true)
    expect(api.follow.isPending.value).toBe(false)
    wrapper.unmount()
  })

  it('팔로잉 상태에서 누르면 언팔로우를 요청한다', async () => {
    vi.mocked(changeFollow).mockResolvedValue({ following: false, followerCount: 2 })
    const { api, wrapper, detail, queryClient } = setup()
    queryClient.setQueryData<Detail>(detailKey, {
      id: 42,
      authorMemberId: 7,
      authorFollowing: true,
    })

    api.toggleFollow(7, true)
    await flushPromises()
    expect(changeFollow).toHaveBeenCalledWith(7, false)
    expect(detail()?.authorFollowing).toBe(false)
    wrapper.unmount()
  })

  it('실패하면 상태를 그대로 두고 실패로 알린다', async () => {
    vi.mocked(changeFollow).mockRejectedValue(new Error('test failure'))
    const { api, wrapper, detail } = setup()

    api.toggleFollow(7, false)
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(false)
    expect(api.follow.isError.value).toBe(true)
    wrapper.unmount()
  })

  it('요청 중에는 다시 눌러도 요청을 더 보내지 않는다', async () => {
    vi.mocked(changeFollow).mockReturnValue(deferred().promise)
    const { api, wrapper } = setup()

    api.toggleFollow(7, false)
    api.toggleFollow(7, false)
    await flushPromises()
    expect(changeFollow).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('비회원이면 팔로우를 요청하지 않는다', async () => {
    const { api, wrapper } = setup({ loggedIn: false })

    api.toggleFollow(7, false)
    await flushPromises()
    expect(changeFollow).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('요청 중에 시작된 재조회가 늦게 도착해도 성공 결과를 덮지 않는다', async () => {
    const request = deferred()
    vi.mocked(changeFollow).mockReturnValue(request.promise)
    const { api, wrapper, queryClient, detail } = setup()
    api.toggleFollow(7, false)
    await flushPromises()

    let resolveStale!: (value: Detail) => void
    void queryClient.fetchQuery({
      queryKey: detailKey,
      queryFn: () =>
        new Promise<Detail>((done) => {
          resolveStale = done
        }),
    })
    await flushPromises()
    request.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    resolveStale?.({ id: 42, authorMemberId: 7, authorFollowing: false })
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(true)
    wrapper.unmount()
  })

  it('요청 중에 다른 계정으로 바뀌면 앞 계정의 결과를 새 계정 상태에 섞지 않는다', async () => {
    const request = deferred()
    vi.mocked(changeFollow).mockReturnValue(request.promise)
    const { api, wrapper, detail } = setup()
    api.toggleFollow(7, false)
    await flushPromises()

    useAuthStore().setAccessToken('another-member-access')
    await flushPromises()
    request.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(false)
    expect(api.follow.isPending.value).toBe(false)
    wrapper.unmount()
  })

  it('성공하면 그 회원을 보여 주는 회원 페이지와 그 작성자의 다른 글 상세를 다시 읽게 하고, 다른 회원 것은 두지 않는다', async () => {
    vi.mocked(changeFollow).mockResolvedValue({ following: true, followerCount: 12 })
    const { api, wrapper, queryClient } = setup()
    const memberInfo = ['member', 7, 'info', 1]
    const otherMemberInfo = ['member', 8, 'info', 1]
    const otherPostOfAuthor = communityKeys.detail(43)
    const postOfOtherAuthor = communityKeys.detail(44)
    const commentsOfAuthorPost = communityKeys.comments(43)
    queryClient.setQueryData(commentsOfAuthorPost, { items: [] })
    queryClient.setQueryData(memberInfo, { memberId: 7, following: false, followerCount: 11 })
    queryClient.setQueryData(otherMemberInfo, { memberId: 8, following: false })
    queryClient.setQueryData(otherPostOfAuthor, {
      id: 43,
      authorMemberId: 7,
      authorFollowing: false,
    })
    queryClient.setQueryData(postOfOtherAuthor, {
      id: 44,
      authorMemberId: 8,
      authorFollowing: false,
    })

    api.toggleFollow(7, false)
    await flushPromises()
    const stale = (key: readonly unknown[]) => queryClient.getQueryState(key)?.isInvalidated
    expect(stale(memberInfo)).toBe(true)
    expect(stale(otherPostOfAuthor)).toBe(true)
    expect(stale(otherMemberInfo)).toBe(false)
    expect(stale(postOfOtherAuthor)).toBe(false)
    expect(stale(commentsOfAuthorPost)).toBe(false)
    // 버튼이 보여 주는 조회는 응답으로 이미 맞췄다
    expect(stale(detailKey)).toBe(false)
    wrapper.unmount()
  })

  it('앞 요청의 응답이 뒤 요청보다 늦게 오면 뒤 요청의 결과를 덮지 않고 서버에서 다시 읽게 한다', async () => {
    const first = deferred()
    const second = deferred()
    vi.mocked(changeFollow).mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    const { api, wrapper, detail, queryClient } = setup()
    api.toggleFollow(7, false)
    await flushPromises()
    // 다른 글에 갔다 돌아오면 화면이 요청 상태를 비워 다시 누를 수 있다
    api.follow.reset()
    api.toggleFollow(7, true)
    await flushPromises()

    second.resolve({ following: false, followerCount: 11 })
    await flushPromises()
    first.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(false)
    // 서버가 두 요청을 어떤 순서로 처리했는지 모르므로 다시 읽어 맞춘다
    expect(queryClient.getQueryState(detailKey)?.isInvalidated).toBe(true)
    wrapper.unmount()
  })

  it('요청 중에 처음 읽기 시작한 같은 작성자의 글 상세는 성공 뒤 다시 읽는다', async () => {
    const request = deferred()
    vi.mocked(changeFollow).mockReturnValue(request.promise)
    const { api, wrapper, queryClient } = setup()
    api.toggleFollow(7, false)
    await flushPromises()

    // 팔로우가 반영되기 전 상태를 읽는 첫 조회가 아직 오지 않았다
    const otherPost = communityKeys.detail(43)
    let resolveStale!: (value: Detail) => void
    const queryFn = vi
      .fn<() => Promise<Detail>>()
      .mockReturnValueOnce(
        new Promise<Detail>((done) => {
          resolveStale = done
        }),
      )
      .mockResolvedValueOnce({ id: 43, authorMemberId: 7, authorFollowing: true })
    const observer = new QueryObserver(queryClient, { queryKey: otherPost, queryFn })
    const unsubscribe = observer.subscribe(() => {})
    await flushPromises()

    request.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    resolveStale({ id: 43, authorMemberId: 7, authorFollowing: false })
    await flushPromises()
    expect(queryClient.getQueryData<Detail>(otherPost)?.authorFollowing).toBe(true)
    expect(queryFn).toHaveBeenCalledTimes(2)
    unsubscribe()
    wrapper.unmount()
  })

  it('같은 작성자의 다른 글에서 뒤에 보낸 요청이 있으면 앞 요청의 늦은 응답을 쓰지 않고 그 작성자 화면을 다시 읽게 한다', async () => {
    const first = deferred()
    const second = deferred()
    vi.mocked(changeFollow).mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    const { api, wrapper, detail, queryClient, shown } = setup()
    api.toggleFollow(7, false)
    await flushPromises()

    // 같은 작성자의 글 43으로 옮겨 언팔로우한다
    const otherPost = communityKeys.detail(43)
    queryClient.setQueryData<Detail>(otherPost, {
      id: 43,
      authorMemberId: 7,
      authorFollowing: true,
    })
    shown.key = otherPost
    api.follow.reset()
    api.toggleFollow(7, true)
    await flushPromises()
    second.resolve({ following: false, followerCount: 11 })
    await flushPromises()

    // 글 42로 돌아와 서버 상태(false)를 다시 읽었다
    queryClient.setQueryData<Detail>(detailKey, {
      id: 42,
      authorMemberId: 7,
      authorFollowing: false,
    })
    first.resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(detail()?.authorFollowing).toBe(false)
    expect(queryClient.getQueryState(detailKey)?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(otherPost)?.isInvalidated).toBe(true)
    wrapper.unmount()
  })
})
