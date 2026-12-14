import { describe, expect, it, vi, beforeEach } from 'vitest'
import { defineComponent } from 'vue'
import { mount } from '@vue/test-utils'
import { VueQueryPlugin, QueryClient, QueryObserver } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import { ApiError, isRequestCanceled } from '@/shared/api'
import { communityKeys } from './communityKeys'

vi.mock('./communityApi', () => ({
  deleteComment: vi.fn<typeof import('./communityApi').deleteComment>(),
}))

import { useDeleteComment } from './useDeleteComment'
import { deleteComment } from './communityApi'

const comments = (...ids: number[]) => ({ items: ids.map((id) => ({ id })) })

function setup() {
  const pinia = createPinia()
  setActivePinia(pinia)
  useAuthStore().setAccessToken('test-access')
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  let mutation!: ReturnType<typeof useDeleteComment>
  mount(
    defineComponent({
      setup() {
        mutation = useDeleteComment()
        return {}
      },
      template: '<div />',
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
  // 글 목록의 댓글 수, 그 글의 상세·댓글, 다른 글의 댓글
  queryClient.setQueryData(communityKeys.list(0, 10), { items: [] })
  queryClient.setQueryData(communityKeys.detail(42), { id: 42 })
  queryClient.setQueryData(communityKeys.comments(42), comments(1, 2, 3))
  queryClient.setQueryData(communityKeys.comments(43), comments(9))
  return { queryClient, mutation }
}

const isInvalidated = (client: QueryClient, key: readonly unknown[]) =>
  client.getQueryState(key)?.isInvalidated

describe('useDeleteComment', () => {
  beforeEach(() => vi.clearAllMocks())

  it('삭제에 성공하면 댓글 목록에서 그 댓글을 바로 빼고, 댓글 수가 담긴 글 목록과 그 글의 상세를 무효로 둔다', async () => {
    vi.mocked(deleteComment).mockResolvedValue()
    const { queryClient, mutation } = setup()

    await mutation.mutateAsync({ postId: 42, commentId: 2 })

    expect(deleteComment).toHaveBeenCalledWith(42, 2)
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1, 3))
    expect(isInvalidated(queryClient, communityKeys.list(0, 10))).toBe(true)
    expect(isInvalidated(queryClient, communityKeys.detail(42))).toBe(true)
    expect(queryClient.getQueryData(communityKeys.comments(43))).toEqual(comments(9))
  })

  it('작성 뒤 확인된 댓글로 남아 있던 댓글도 지워 다시 보이지 않는다', async () => {
    vi.mocked(deleteComment).mockResolvedValue()
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.confirmedComments(42), [{ id: 2 }, { id: 4 }])

    await mutation.mutateAsync({ postId: 42, commentId: 2 })

    expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([{ id: 4 }])
  })

  it('삭제 전에 시작된 댓글 조회가 늦게 끝나도 지운 댓글을 되살리지 않는다', async () => {
    const { queryClient, mutation } = setup()
    let finishOldRead!: (result: ReturnType<typeof comments>) => void
    const queryFn = vi
      .fn<() => Promise<ReturnType<typeof comments>>>(() => Promise.resolve(comments(1, 3)))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          finishOldRead = resolve
        }),
      )
    const observer = new QueryObserver(queryClient, {
      queryKey: communityKeys.comments(42),
      queryFn,
    })
    const unsubscribe = observer.subscribe(() => {})
    try {
      await vi.waitFor(() => expect(queryFn).toHaveBeenCalledTimes(1))
      vi.mocked(deleteComment).mockResolvedValue()

      await mutation.mutateAsync({ postId: 42, commentId: 2 })
      finishOldRead(comments(1, 2, 3))
      await new Promise((resolve) => setTimeout(resolve))

      expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1, 3))
    } finally {
      unsubscribe()
    }
  })

  it('삭제에 실패하면 댓글 캐시를 그대로 둔다', async () => {
    vi.mocked(deleteComment).mockRejectedValue(new Error('실패'))
    const { queryClient, mutation } = setup()

    await expect(mutation.mutateAsync({ postId: 42, commentId: 2 })).rejects.toThrow('실패')

    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1, 2, 3))
    expect(isInvalidated(queryClient, communityKeys.comments(42))).toBe(false)
  })

  it('COMMENT_NOT_FOUND면 댓글 목록과 작성 뒤 확인된 댓글 두 캐시에서 빼 되살리지 않는다', async () => {
    vi.mocked(deleteComment).mockRejectedValue(new ApiError(404, 'COMMENT_NOT_FOUND', []))
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.confirmedComments(42), [{ id: 7 }, { id: 8 }])
    queryClient.setQueryData(communityKeys.comments(42), comments(1, 7))

    await expect(mutation.mutateAsync({ postId: 42, commentId: 7 })).rejects.toThrow(ApiError)

    expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([{ id: 8 }])
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1))
  })

  it('작성 뒤 확인된 댓글에만 있고 댓글 목록에는 없는 댓글이 COMMENT_NOT_FOUND여도 되살리지 않는다', async () => {
    vi.mocked(deleteComment).mockRejectedValue(new ApiError(404, 'COMMENT_NOT_FOUND', []))
    const { queryClient, mutation } = setup()
    queryClient.setQueryData(communityKeys.confirmedComments(42), [{ id: 7 }])

    await expect(mutation.mutateAsync({ postId: 42, commentId: 7 })).rejects.toThrow(ApiError)

    expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([])
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1, 2, 3))
  })

  it('첫 댓글 목록 조회가 끝나기 전에 삭제하면 멈춘 조회를 다시 시작해 전체 목록을 받는다', async () => {
    const { queryClient, mutation } = setup()
    queryClient.removeQueries({ queryKey: communityKeys.comments(42), exact: true })
    queryClient.setQueryData(communityKeys.confirmedComments(42), [{ id: 7 }])
    const queryFn = vi
      .fn<() => Promise<ReturnType<typeof comments>>>(() => Promise.resolve(comments(1)))
      .mockReturnValueOnce(new Promise(() => {}))
    const observer = new QueryObserver(queryClient, {
      queryKey: communityKeys.comments(42),
      queryFn,
    })
    const unsubscribe = observer.subscribe(() => {})
    try {
      await vi.waitFor(() => expect(queryFn).toHaveBeenCalledTimes(1))
      vi.mocked(deleteComment).mockResolvedValue()

      await mutation.mutateAsync({ postId: 42, commentId: 7 })

      await vi.waitFor(() => {
        expect(queryFn).toHaveBeenCalledTimes(2)
        expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1))
      })
    } finally {
      unsubscribe()
    }
  })

  it('없거나 이미 삭제된 댓글(COMMENT_NOT_FOUND)이면 댓글 목록을 다시 불러오게 무효로 둔다', async () => {
    vi.mocked(deleteComment).mockRejectedValue(new ApiError(404, 'COMMENT_NOT_FOUND', []))
    const { queryClient, mutation } = setup()

    await expect(mutation.mutateAsync({ postId: 42, commentId: 2 })).rejects.toThrow(ApiError)

    expect(isInvalidated(queryClient, communityKeys.comments(42))).toBe(true)
    expect(isInvalidated(queryClient, communityKeys.list(0, 10))).toBe(true)
  })

  it('글이 없거나 삭제됐으면(POST_NOT_FOUND) 그 글의 상세·댓글 캐시와 글 목록을 지운다', async () => {
    vi.mocked(deleteComment).mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    const { queryClient, mutation } = setup()

    await expect(mutation.mutateAsync({ postId: 42, commentId: 2 })).rejects.toThrow(ApiError)

    expect(queryClient.getQueryData(communityKeys.detail(42))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.comments(42))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.list(0, 10))).toBeUndefined()
    expect(queryClient.getQueryData(communityKeys.comments(43))).toEqual(comments(9))
  })

  it('삭제 중 로그인 세대가 바뀌면 앞 세대 결과로 댓글을 빼지 않고, 지금 세션이 다시 조회하게 무효로 둔 뒤 취소로 끝난다', async () => {
    const { queryClient, mutation } = setup()
    vi.mocked(deleteComment).mockImplementation(async () => {
      useAuthStore().logout()
    })

    const failure = await mutation
      .mutateAsync({ postId: 42, commentId: 2 })
      .catch((e: unknown) => e)

    expect(isRequestCanceled(failure)).toBe(true)
    expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual(comments(1, 2, 3))
    expect(isInvalidated(queryClient, communityKeys.comments(42))).toBe(true)
    expect(isInvalidated(queryClient, communityKeys.list(0, 10))).toBe(true)
  })
})
