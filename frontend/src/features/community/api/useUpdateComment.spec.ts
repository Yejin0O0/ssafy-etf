import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import { ApiError } from '@/shared/api'
import { fetchComments, updateComment, type CommentItem } from './communityApi'
import { communityKeys } from './communityKeys'
import { useCommentList } from './useCommentList'
import { useUpdateComment } from './useUpdateComment'

vi.mock('./communityApi', () => ({
  updateComment: vi.fn<typeof updateComment>(),
  fetchComments: vi.fn<typeof fetchComments>(),
}))

const original: CommentItem = {
  id: 1,
  content: '원래 댓글',
  authorNickname: '테스트 회원',
  characterType: null,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: null,
  isOwner: true,
}
const saved: CommentItem = { ...original, content: '고친 댓글', updatedAt: '2026-01-02T00:00:00Z' }

let queryClient: QueryClient
afterEach(() => {
  queryClient?.clear()
  vi.resetAllMocks()
})

function mountWith(withList: boolean, pinia = createPinia()) {
  setActivePinia(pinia)
  queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return mount(
    defineComponent({
      setup() {
        if (withList) useCommentList(42)
        const update = useUpdateComment()
        return {
          submit: () =>
            update.mutateAsync({ postId: 42, commentId: 1, body: { content: '고친 댓글' } }),
        }
      },
      template: '<div />',
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
}

it('저장 전에 시작된 댓글 목록 조회가 늦게 끝나도 고친 댓글을 이전 본문으로 덮지 않는다', async () => {
  let resolveStale!: (value: { items: CommentItem[] }) => void
  vi.mocked(fetchComments)
    .mockResolvedValueOnce({ items: [original] })
    .mockReturnValueOnce(new Promise((done) => (resolveStale = done)))
    .mockResolvedValue({ items: [saved] })
  vi.mocked(updateComment).mockResolvedValueOnce(saved)
  const wrapper = mountWith(true)
  await vi.waitFor(() => expect(queryClient.getQueryData(communityKeys.comments(42))).toBeDefined())
  // 저장 전에 다시 읽기가 시작됐다
  void queryClient.invalidateQueries({ queryKey: communityKeys.comments(42) })
  await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(2))

  await wrapper.vm.submit()
  expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [saved] })
  resolveStale({ items: [original] })
  await flushPromises()

  expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [saved] })
  wrapper.unmount()
})

it('목록을 받기 전에 등록이 확인된 댓글도 고친 본문으로 바꾼다', async () => {
  vi.mocked(updateComment).mockResolvedValueOnce(saved)
  const wrapper = mountWith(false)
  queryClient.setQueryData(communityKeys.confirmedComments(42), [original])

  await wrapper.vm.submit()

  expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([saved])
  wrapper.unmount()
})

it('저장 중 인증 세대가 바뀌면 이전 응답을 반영하지 않고 취소로 끝내며 댓글 목록을 다시 읽게 한다', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  auth.setAccessToken('first-token')
  let resolve!: (comment: CommentItem) => void
  vi.mocked(updateComment).mockReturnValueOnce(new Promise((done) => (resolve = done)))
  const wrapper = mountWith(false, pinia)
  queryClient.setQueryData(communityKeys.comments(42), { items: [original] })

  const submit = wrapper.vm.submit()
  await vi.waitFor(() => expect(updateComment).toHaveBeenCalled())
  auth.setAccessToken('second-token')
  resolve(saved)

  await expect(submit).rejects.toBeDefined()
  expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [original] })
  expect(queryClient.getQueryState(communityKeys.comments(42))?.isInvalidated).toBe(true)
  wrapper.unmount()
})

it('없는 댓글(COMMENT_NOT_FOUND)이면 목록 전에 확인된 댓글에서도 빼 다시 읽은 목록에 되살아나지 않게 한다', async () => {
  vi.mocked(updateComment).mockRejectedValueOnce(new ApiError(404, 'COMMENT_NOT_FOUND', []))
  const wrapper = mountWith(false)
  const other = { ...original, id: 2 }
  queryClient.setQueryData(communityKeys.confirmedComments(42), [original, other])

  await expect(wrapper.vm.submit()).rejects.toBeInstanceOf(ApiError)

  expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([other])
  wrapper.unmount()
})

it('저장 뒤 목록 조회를 멈추길 기다리는 사이 인증 세대가 바뀌면 이전 계정의 응답을 캐시에 쓰지 않는다', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  auth.setAccessToken('first-token')
  vi.mocked(updateComment).mockResolvedValueOnce(saved)
  const wrapper = mountWith(false, pinia)
  queryClient.setQueryData(communityKeys.comments(42), { items: [original] })
  queryClient.setQueryData(communityKeys.confirmedComments(42), [original])
  const cancel = queryClient.cancelQueries.bind(queryClient)
  vi.spyOn(queryClient, 'cancelQueries').mockImplementationOnce(async (...args) => {
    auth.setAccessToken('second-token')
    return cancel(...args)
  })

  await expect(wrapper.vm.submit()).rejects.toBeDefined()

  expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [original] })
  expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([original])
  expect(queryClient.getQueryState(communityKeys.comments(42))?.isInvalidated).toBe(true)
  wrapper.unmount()
})

it('저장 중 인증 세대가 바뀌면 진행 중인 낡은 목록 조회를 멈추고 지금 계정으로 다시 읽는다', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  auth.setAccessToken('first-token')
  let resolveSave!: (comment: CommentItem) => void
  vi.mocked(updateComment).mockReturnValueOnce(new Promise((done) => (resolveSave = done)))
  let resolveStale!: (value: { items: CommentItem[] }) => void
  vi.mocked(fetchComments)
    .mockReturnValueOnce(new Promise((done) => (resolveStale = done)))
    .mockResolvedValue({ items: [saved] })
  const wrapper = mountWith(true, pinia)

  const submit = wrapper.vm.submit()
  await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(1))
  auth.setAccessToken('second-token')
  resolveSave(saved)
  await expect(submit).rejects.toBeDefined()
  resolveStale({ items: [original] })
  await flushPromises()

  await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(2))
  await vi.waitFor(() =>
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [saved] }),
  )
  wrapper.unmount()
})

it('없는 댓글(COMMENT_NOT_FOUND)이면 지우기 전 목록을 읽던 첫 조회를 재사용하지 않고 다시 읽는다', async () => {
  let resolveStale!: (value: { items: CommentItem[] }) => void
  vi.mocked(fetchComments)
    .mockReturnValueOnce(new Promise((done) => (resolveStale = done)))
    .mockResolvedValue({ items: [] })
  vi.mocked(updateComment).mockRejectedValueOnce(new ApiError(404, 'COMMENT_NOT_FOUND', []))
  const wrapper = mountWith(true)
  await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(1))

  await expect(wrapper.vm.submit()).rejects.toBeInstanceOf(ApiError)
  resolveStale({ items: [original] })
  await flushPromises()

  await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(2))
  await vi.waitFor(() =>
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [] }),
  )
  wrapper.unmount()
})
