import { describe, expect, it, vi, beforeEach } from 'vitest'
import { defineComponent } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { VueQueryPlugin, QueryClient } from '@tanstack/vue-query'

vi.mock('./communityApi', () => ({
  fetchComments: vi.fn<typeof import('./communityApi').fetchComments>(),
}))

import { useCommentList } from './useCommentList'
import { fetchComments } from './communityApi'

function mountHook(postId: number) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  mount(
    defineComponent({
      setup() {
        useCommentList(postId)
        return {}
      },
      template: '<div />',
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )
}

describe('useCommentList', () => {
  beforeEach(() => vi.clearAllMocks())

  it('유효한 postId면 fetchComments를 호출한다', async () => {
    vi.mocked(fetchComments).mockResolvedValue({ items: [] })
    mountHook(42)
    await vi.waitFor(() => expect(vi.mocked(fetchComments)).toHaveBeenCalledWith(42))
  })

  it('postId가 NaN이면 fetchComments를 호출하지 않는다', async () => {
    mountHook(NaN)
    await flushPromises()
    expect(vi.mocked(fetchComments)).not.toHaveBeenCalled()
  })
})
