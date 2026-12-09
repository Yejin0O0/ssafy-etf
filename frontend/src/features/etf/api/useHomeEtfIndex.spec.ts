import { afterEach, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { http } from '@/shared/api'

import { homeEtfIndexFixture } from '../homeIndexFixture'
import { useHomeEtfIndex } from './useHomeEtfIndex'

afterEach(() => vi.restoreAllMocks())

it('고정 키 home-index로 조회하고 1시간마다 다시 받는다 (ADR 0034)', async () => {
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: homeEtfIndexFixture })
  const queryClient = new QueryClient()
  mount(
    defineComponent({
      setup() {
        useHomeEtfIndex()
        return () => h('div')
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )
  await flushPromises()
  expect(get).toHaveBeenCalledWith('/api/v1/home/etf-index', { signal: expect.any(AbortSignal) })
  const query = queryClient.getQueryCache().find({ queryKey: ['home-index'], exact: true })
  expect(query?.state.data).toEqual(homeEtfIndexFixture)
  const options = query?.options as { staleTime?: number; refetchInterval?: number }
  expect(options.staleTime).toBe(60 * 60 * 1000)
  expect(options.refetchInterval).toBe(60 * 60 * 1000)
})
