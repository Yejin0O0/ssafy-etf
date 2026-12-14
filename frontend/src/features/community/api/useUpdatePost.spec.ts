import { describe, expect, it, vi } from 'vitest'
import { defineComponent, ref } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'

vi.mock('./communityApi', () => ({
  fetchPost: vi.fn<typeof import('./communityApi').fetchPost>(),
  updatePost: vi.fn<typeof import('./communityApi').updatePost>(),
}))

import { fetchPost, updatePost, type PostDetailItem } from './communityApi'
import { communityKeys } from './communityKeys'
import { usePostDetail } from './usePostDetail'
import { useUpdatePost } from './useUpdatePost'

const detail = (title: string) => ({ id: 7, title }) as PostDetailItem

describe('useUpdatePost', () => {
  it('저장 전에 시작된 상세 조회가 저장 뒤에 끝나도 저장된 글을 이전 내용으로 덮지 않는다', async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    vi.mocked(fetchPost).mockResolvedValueOnce(detail('이전 제목'))
    let update!: ReturnType<typeof useUpdatePost>
    let refetch!: () => Promise<unknown>
    mount(
      defineComponent({
        setup() {
          refetch = usePostDetail(ref(7)).refetch
          update = useUpdatePost()
          return {}
        },
        template: '<div />',
      }),
      { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
    )
    await flushPromises()

    let resolveStale!: (post: PostDetailItem) => void
    vi.mocked(fetchPost).mockReturnValueOnce(new Promise((r) => (resolveStale = r)))
    void refetch()
    vi.mocked(updatePost).mockResolvedValue(detail('새 제목'))
    await update.mutateAsync({
      postId: 7,
      body: { title: '새 제목', content: '본문', etfTicker: null },
    })
    resolveStale(detail('이전 제목'))
    await flushPromises()

    expect(queryClient.getQueryData<PostDetailItem>(communityKeys.detail(7))?.title).toBe('새 제목')
  })
})
