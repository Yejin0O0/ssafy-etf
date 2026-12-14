import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { http } from '@/shared/api'
import PostEtfTagPicker, { type PostEtfTag } from './PostEtfTagPicker.vue'

// MVP-C03·C04 공통: ETF 태그 선택
const etf = (ticker: string, name: string) => ({
  ticker,
  name,
  assetClass: 'STOCK' as const,
  region: 'KR' as const,
  yieldMultiple: 1,
  shortTermCash: false,
  riskLevel: 3,
  totalFee: 0.0005,
  netAssets: 50_000_000_000,
  closePrice: 10_000,
  changeRate: 0.001,
  tradeValue: 1_000_000_000,
  stale: false,
  missingReasons: {},
  matchType: 'CONTAINS' as const,
})
const SIX = [1, 2, 3, 4, 5, 6].map((n) => etf(`00000${n}`, `테스트ETF ${n}호`))
const result = (items: unknown[]) => ({
  data: {
    items,
    baseDate: '2026-12-04',
    page: { number: 0, size: 5, hasNext: items.length > 5, totalCount: items.length },
  },
})

let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
})

function render(modelValue: PostEtfTag | null = null) {
  wrapper = mount(PostEtfTagPicker, {
    props: {
      modelValue,
      'onUpdate:modelValue': (next: PostEtfTag | null) => wrapper.setProps({ modelValue: next }),
    },
    global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] },
    attachTo: document.body,
  })
}

async function type(value: string) {
  const input = wrapper.get('input[role="combobox"]')
  await input.trigger('focus')
  await input.setValue(value)
  await flushPromises()
}

const options = () => wrapper.findAll('[role="option"]')
const tag = () => wrapper.find('[data-etf-tag]')
const current = () => (wrapper.props() as { modelValue: PostEtfTag | null }).modelValue

describe('PostEtfTagPicker', () => {
  it('종목명·종목코드 검색은 관련도순으로 부르고 상장 ETF 후보를 최대 5개 보여준다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(result(SIX))
    render()
    await type('테스트')
    expect(get).toHaveBeenCalledWith('/api/v1/etfs', {
      params: { q: '테스트', sort: 'relevance', page: 0, size: 5 },
      signal: expect.anything(),
    })
    expect(options()).toHaveLength(5)
    // 태그 고르기에는 검색 결과 전체 보기가 없다
    expect(wrapper.find('[data-see-all]').exists()).toBe(false)
  })

  it('후보를 고르면 그 ETF가 태그로 보이고 검색 결과가 닫힌다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(SIX.slice(0, 2)))
    render()
    await type('테스트')
    await options()[1]!.trigger('mousedown')
    await flushPromises()
    expect(current()).toEqual({ ticker: '000002', name: '테스트ETF 2호' })
    expect(tag().text()).toContain('테스트ETF 2호')
    expect(options()).toHaveLength(0)
    expect((wrapper.get('input[role="combobox"]').element as HTMLInputElement).value).toBe('')
  })

  it('다른 ETF를 고르면 기존 태그를 바꾼다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(SIX.slice(0, 3)))
    render({ ticker: '000001', name: '테스트ETF 1호' })
    await type('테스트')
    await options()[2]!.trigger('mousedown')
    await flushPromises()
    expect(current()).toEqual({ ticker: '000003', name: '테스트ETF 3호' })
  })

  it('태그 옆 삭제 버튼을 누르면 태그를 뺀다', async () => {
    render({ ticker: '000001', name: '테스트ETF 1호' })
    await wrapper.get('[data-etf-tag] button').trigger('click')
    expect(current()).toBeNull()
    expect(tag().exists()).toBe(false)
  })

  it('결과가 없거나 검색을 취소해도 기존 태그를 그대로 둔다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result([]))
    render({ ticker: '000001', name: '테스트ETF 1호' })
    await type('없는이름')
    expect(wrapper.text()).toContain('검색 결과가 없어요')
    await wrapper.get('input[role="combobox"]').trigger('keydown', { key: 'Escape' })
    await type('')
    expect(current()).toEqual({ ticker: '000001', name: '테스트ETF 1호' })
    expect(tag().text()).toContain('테스트ETF 1호')
  })

  it('검색창에서 Enter를 눌러도 태그나 화면이 바뀌지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(SIX.slice(0, 1)))
    render()
    await type('테스트')
    await wrapper.get('input[role="combobox"]').trigger('keydown', { key: 'Escape' })
    await wrapper.get('input[role="combobox"]').trigger('keydown', { key: 'Enter' })
    expect(current()).toBeNull()
  })
})
