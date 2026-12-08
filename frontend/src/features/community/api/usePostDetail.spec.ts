import { describe, expect, it, vi, beforeEach } from 'vitest'
import { defineComponent, ref } from 'vue'
import { mount } from '@vue/test-utils'
import { VueQueryPlugin, QueryClient } from '@tanstack/vue-query'

vi.mock('./communityApi', () => ({
  fetchPost: vi.fn<typeof import('./communityApi').fetchPost>(),
}))

import { usePostDetail } from './usePostDetail'
import { fetchPost } from './communityApi'

function mountHook(postId: number) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  mount(
    defineComponent({
      setup() {
        usePostDetail(ref(postId))
        return {}
      },
      template: '<div />',
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )
}

describe('usePostDetail', () => {
  beforeEach(() => vi.clearAllMocks())

  it('유효한 postId면 fetchPost를 호출한다', async () => {
    vi.mocked(fetchPost).mockResolvedValue({} as never)
    mountHook(42)
    await new Promise((r) => setTimeout(r, 50))
    expect(vi.mocked(fetchPost)).toHaveBeenCalledWith(42)
  })

  it('postId가 NaN이면 fetchPost를 호출하지 않는다', async () => {
    mountHook(NaN)
    await new Promise((r) => setTimeout(r, 50))
    expect(vi.mocked(fetchPost)).not.toHaveBeenCalled()
  })
})
