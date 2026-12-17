import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { http } from '@/shared/api'

import type { EtfCompareCandidates } from '../types'
import { useEtfCompareCandidates } from './useEtfCompareCandidates'

afterEach(() => vi.restoreAllMocks())

const empty: EtfCompareCandidates = { sameIndex: [], holdingOverlap: [] }

function run(enabled: boolean) {
  const queryClient = new QueryClient()
  mount(
    defineComponent({
      setup() {
        useEtfCompareCandidates('000000', enabled)
        return () => h('div')
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )
  return queryClient
}

describe('useEtfCompareCandidates (CMP-03)', () => {
  it('상장 ETF면 비교 후보 API를 부르고 etf 키 아래에 둔다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue({ data: empty })
    const queryClient = run(true)
    await flushPromises()
    expect(get).toHaveBeenCalledWith('/api/v1/etfs/000000/compare-candidates', {
      signal: expect.any(AbortSignal),
    })
    const query = queryClient
      .getQueryCache()
      .find({ queryKey: ['etf', 'compare-candidates', '000000'], exact: true })
    expect(query?.state.data).toEqual(empty)
  })

  it('상장폐지 ETF처럼 끄면 API를 부르지 않는다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue({ data: empty })
    run(false)
    await flushPromises()
    expect(get).not.toHaveBeenCalled()
  })
})
