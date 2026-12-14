import { describe, expect, it, vi, beforeEach } from 'vitest'
import { defineComponent } from 'vue'
import { mount } from '@vue/test-utils'
import { VueQueryPlugin, QueryClient, QueryObserver } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import { ApiError, isRequestCanceled } from '@/shared/api'
import { communityKeys } from './communityKeys'

vi.mock('./communityApi', () => ({
  deletePost: vi.fn<typeof import('./communityApi').deletePost>(),
}))

import { useDeletePost } from './useDeletePost'
import { deletePost } from './communityApi'

function setup() {
  const pinia = createPinia()
  setActivePinia(pinia)
  useAuthStore().setAccessToken('test-access')
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  let mutation!: ReturnType<typeof useDeletePost>
  mount(
    defineComponent({
      setup() {
        mutation = useDeletePost()
        return {}
      },
      template: '<div />',
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
  return { queryClient, mutation }
}

describe('useDeletePost', () => {
  beforeEach(() => vi.clearAllMocks())

  it('세대가 바뀐 뒤 시작된 첫 조회가 삭제 후 조회를 대신하지 못한다', async () => {
    const { queryClient, mutation } = setup()
    let finishDelete!: () => void
    vi.mocked(deletePost).mockImplementation(
      () =>
        new Promise<void>((resolve) => {
          finishDelete = resolve
        }),
    )
    const deletion = mutation.mutateAsync(42).catch((error: unknown) => error)
    await vi.waitFor(() => expect(deletePost).toHaveBeenCalledWith(42))
    useAuthStore().logout()

    let finishOldRead!: (result: { items: number[] }) => void
    const oldRead = new Promise<{ items: number[] }>((resolve) => {
      finishOldRead = resolve
    })
    const queryFn = vi
      .fn<() => Promise<{ items: number[] }>>(() => Promise.resolve({ items: [] }))
      .mockReturnValueOnce(oldRead)
    const queryKey = communityKeys.list(0, 10)
    const observer = new QueryObserver(queryClient, { queryKey, queryFn })
    const unsubscribe = observer.subscribe(() => {})
    try {
      expect(queryClient.getQueryData(queryKey)).toBeUndefined()
      expect(queryFn).toHaveBeenCalledTimes(1)
      finishDelete()
      expect(isRequestCanceled(await deletion)).toBe(true)
      finishOldRead({ items: [42] })
      await vi.waitFor(() => {
        expect(queryFn).toHaveBeenCalledTimes(2)
        expect(queryClient.getQueryData(queryKey)).toEqual({ items: [] })
      })
    } finally {
      unsubscribe()
    }
  })

  it('삭제에 성공하면 글 목록·회원 글 목록·그 글의 상세와 댓글 캐시를 지운다', async () => {
    vi.mocked(deletePost).mockResolvedValue()
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.list(0, 10), { items: [] })
    queryClient.setQueryData(communityKeys.following(0, 10), { items: [] })
    queryClient.setQueryData(['member', 7, 'posts', 0], { items: [] })
    queryClient.setQueryData(communityKeys.detail(42), { id: 42 })
    queryClient.setQueryData(communityKeys.comments(42), { items: [] })
    queryClient.setQueryData(communityKeys.detail(43), { id: 43 })

    await mutation.mutateAsync(42)

    expect(deletePost).toHaveBeenCalledWith(42)
    expect(queryClient.getQueryData(communityKeys.list(0, 10))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.following(0, 10))).toBeUndefined()
    expect(queryClient.getQueryData(['member', 7, 'posts', 0])).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.detail(42))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.comments(42))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.detail(43))).toEqual({ id: 43 })
  })

  it('삭제에 실패하면 캐시를 그대로 둔다', async () => {
    vi.mocked(deletePost).mockRejectedValue(new Error('실패'))
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.list(0, 10), { items: [] })
    queryClient.setQueryData(communityKeys.detail(42), { id: 42 })

    await expect(mutation.mutateAsync(42)).rejects.toThrow('실패')

    expect(queryClient.getQueryData(communityKeys.list(0, 10))).toEqual({ items: [] })
    expect(queryClient.getQueryData(communityKeys.detail(42))).toEqual({ id: 42 })
  })

  it('이미 삭제된 글(POST_NOT_FOUND)이면 성공처럼 지운 글의 캐시를 지운다', async () => {
    vi.mocked(deletePost).mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.list(0, 10), { items: [] })
    queryClient.setQueryData(communityKeys.detail(42), { id: 42 })

    await expect(mutation.mutateAsync(42)).rejects.toThrow(ApiError)

    expect(queryClient.getQueryData(communityKeys.list(0, 10))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.detail(42))).toBeUndefined()
  })

  it('삭제 중 로그인 세대가 바뀌면 앞 세대 결과로 캐시를 지우지 않고, 지금 세션이 다시 조회하게 무효로 둔 뒤 취소로 끝난다', async () => {
    const { queryClient, mutation } = setup()
    vi.mocked(deletePost).mockImplementation(async () => {
      useAuthStore().logout()
    })
    queryClient.setQueryData(communityKeys.list(0, 10), { items: [] })
    queryClient.setQueryData(communityKeys.detail(42), { id: 42 })
    queryClient.setQueryData(['member', 7, 'posts', 0], { items: [] })

    const failure = await mutation.mutateAsync(42).catch((e: unknown) => e)

    expect(isRequestCanceled(failure)).toBe(true)
    expect(queryClient.getQueryData(communityKeys.list(0, 10))).toEqual({ items: [] })
    expect(queryClient.getQueryState(communityKeys.list(0, 10))?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(communityKeys.detail(42))?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['member', 7, 'posts', 0])?.isInvalidated).toBe(true)
  })
})
