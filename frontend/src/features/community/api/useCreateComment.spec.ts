import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import { createComment, fetchComments, type CommentItem } from './communityApi'
import { communityKeys } from './communityKeys'
import { useCommentList } from './useCommentList'
import { useCreateComment } from './useCreateComment'

vi.mock('./communityApi', () => ({
  createComment: vi.fn<typeof createComment>(),
  fetchComments: vi.fn<typeof fetchComments>(),
}))

function pendingComments() {
  let resolve!: (value: Awaited<ReturnType<typeof fetchComments>>) => void
  const promise = new Promise<Awaited<ReturnType<typeof fetchComments>>>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

it('첫 댓글 조회 중에 등록해도 저장 후의 댓글 목록을 표시한다', async () => {
  const postId = 42
  const savedComment: CommentItem = {
    id: 1,
    content: '새 댓글',
    authorNickname: '테스트 회원',
    characterType: null,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: null,
    isOwner: true,
  }
  const initial = pendingComments()
  const refreshed = pendingComments()
  vi.mocked(fetchComments)
    .mockReturnValueOnce(initial.promise)
    .mockReturnValueOnce(refreshed.promise)
  vi.mocked(createComment).mockResolvedValueOnce(savedComment)
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const wrapper = mount(
    defineComponent({
      setup() {
        useCommentList(postId)
        const create = useCreateComment()
        return { submit: () => create.mutateAsync({ postId, body: { content: '새 댓글' } }) }
      },
      template: '<div />',
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )

  try {
    await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(1))
    await expect(wrapper.vm.submit()).resolves.toEqual(savedComment)
    await vi.waitFor(() => expect(fetchComments).toHaveBeenCalledTimes(2))

    refreshed.resolve({ items: [savedComment] })
    await vi.waitFor(() =>
      expect(queryClient.getQueryData(communityKeys.comments(postId))).toEqual({
        items: [savedComment],
      }),
    )
    initial.resolve({ items: [] })
    await flushPromises()
    expect(queryClient.getQueryData(communityKeys.comments(postId))).toEqual({
      items: [savedComment],
    })
  } finally {
    wrapper.unmount()
    queryClient.clear()
  }
})
