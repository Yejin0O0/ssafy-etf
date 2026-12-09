import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin, focusManager, onlineManager } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError, http } from '@/shared/api'
import EtfListPage from './EtfListPage.vue'

let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
})

const etf = (ticker: string, name: string) => ({
  ticker,
  name,
  assetClass: 'BOND' as const,
  region: 'DOMESTIC' as const,
  yieldMultiple: 1,
  shortTermCash: false,
  riskLevel: 5,
  totalFee: 0.0005,
  netAssets: 50_000_000_000,
  closePrice: 100_000,
  changeRate: 0.001,
  stale: false,
  missingReasons: {},
})
const blank = {
  ...etf('000002', '테스트ETF 결측'),
  assetClass: null,
  region: null,
  yieldMultiple: null,
  riskLevel: null,
  totalFee: null,
  netAssets: null,
  closePrice: null,
  changeRate: null,
}
const page = (items: unknown[], baseDate: string | null = '2026-12-04') => ({
  data: {
    items,
    baseDate,
    page: { number: 0, size: 20, hasNext: false, totalCount: items.length },
  },
})

async function render() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etfs', component: EtfListPage },
      { path: '/etf/:ticker', component: { template: '<div>상세</div>' } },
    ],
  })
  await router.push('/etfs')
  wrapper = mount(
    { template: '<RouterView />' },
    { global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] } },
  )
  await flushPromises()
  return router
}

describe('ETF 목록 화면', () => {
  it('목록 상단에 종가 기준일과 출처를 보여준다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(wrapper.text()).toContain('12월 4일 종가 기준')
    expect(wrapper.text()).toContain('출처: 한국거래소 통계정보, 제로인(ETFro)')
  })

  it('첫 페이지를 순자산총액순 20개로 요청한다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(get).toHaveBeenCalledWith('/api/v1/etfs', {
      params: { page: 0, size: 20, sort: 'netAssets,desc' },
      signal: expect.any(AbortSignal),
    })
  })

  it('값이 비어 있는 ETF도 목록에 남는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권'), blank]))
    await render()
    expect(wrapper.findAll('ul[aria-label="ETF 목록"] > li')).toHaveLength(2)
    expect(wrapper.text()).toContain('테스트ETF 결측')
  })

  it('행을 누르면 그 ETF 상세 화면으로 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    const router = await render()
    await wrapper.get('a[href="/etf/000001"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/etf/000001')
  })

  it('목록에 찜 버튼이 없다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(wrapper.find('[aria-label="관심 ETF 찜"]').exists()).toBe(false)
  })

  // 다른 탭을 보고 돌아온 것만으로 보이는 일반 목록을 갱신하지 않는다 (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신)
  it('다른 탭을 보고 돌아오거나 네트워크가 다시 연결돼도 목록을 다시 조회하지 않는다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(get).toHaveBeenCalledTimes(1)
    focusManager.setFocused(false)
    focusManager.setFocused(true)
    onlineManager.setOnline(false)
    onlineManager.setOnline(true)
    await flushPromises()
    expect(get).toHaveBeenCalledTimes(1)
    focusManager.setFocused(undefined)
  })

  it('공개된 종가가 없으면 기준일 대신 빈 상태를 보여준다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([], null))
    await render()
    expect(wrapper.text()).not.toContain('종가 기준')
    expect(wrapper.text()).toContain('아직 보여줄 ETF가 없어요')
  })

  it('조회가 실패하면 다시 시도를 보여준다', async () => {
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
    await render()
    expect(wrapper.text()).toContain('다시 시도')
  })
})
