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
  tradeValue: 188_500_000_000,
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

async function render(path = '/etfs') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etfs', component: EtfListPage },
      { path: '/etf/:ticker', component: { template: '<div>상세</div>' } },
    ],
  })
  await router.push(path)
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

  // 정렬 선택 (MVP-L08)
  const sortChip = (label: string) =>
    wrapper.findAll('[aria-label="정렬"] button').find((button) => button.text() === label)!

  it('기본 정렬은 순자산총액순이고 "투자금 많은 순"이 선택돼 있다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(sortChip('투자금 많은 순').attributes('aria-pressed')).toBe('true')
    expect(wrapper.text()).toContain('사람들이 많이 투자한 ETF부터')
  })

  it('정렬 선택에 네 라벨이 보이고, 고른 정렬의 한 줄 설명이 보인다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(wrapper.findAll('[aria-label="정렬"] button').map((button) => button.text())).toEqual([
      '투자금 많은 순',
      '수수료 싼 순',
      '최근 많이 오른 순',
      '거래 많은 순',
    ])
    for (const [label, description] of [
      ['수수료 싼 순', '1년 동안 떼는 비용이 적은 ETF부터'],
      ['최근 많이 오른 순', '직전 거래일보다 많이 오른 ETF부터'],
      ['거래 많은 순', '최근 거래일에 많이 사고판 ETF부터'],
    ] as const) {
      await sortChip(label).trigger('click')
      await flushPromises()
      expect(wrapper.text()).toContain(description)
    }
  })

  it('정렬을 바꾸면 URL 쿼리가 바뀌고 그 정렬로 첫 페이지부터 다시 요청한다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    const router = await render()
    await sortChip('수수료 싼 순').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ sort: 'totalFee,asc' })
    expect(sortChip('수수료 싼 순').attributes('aria-pressed')).toBe('true')
    expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
      params: { page: 0, size: 20, sort: 'totalFee,asc' },
      signal: expect.any(AbortSignal),
    })
  })

  it('기본 정렬로 돌아오면 URL에서 정렬 쿼리를 뺀다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    const router = await render('/etfs?sort=tradeValue,desc')
    await sortChip('투자금 많은 순').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({})
  })

  it('URL 쿼리의 정렬로 들어오면 그 정렬로 요청하고 선택해 둔다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render('/etfs?sort=changeRate,desc')
    expect(get).toHaveBeenCalledWith('/api/v1/etfs', {
      params: { page: 0, size: 20, sort: 'changeRate,desc' },
      signal: expect.any(AbortSignal),
    })
    expect(sortChip('최근 많이 오른 순').attributes('aria-pressed')).toBe('true')
  })

  it('지원하지 않는 정렬 쿼리면 순자산총액순으로 요청한다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render('/etfs?sort=name,asc')
    expect(get).toHaveBeenCalledWith('/api/v1/etfs', {
      params: { page: 0, size: 20, sort: 'netAssets,desc' },
      signal: expect.any(AbortSignal),
    })
    expect(sortChip('투자금 많은 순').attributes('aria-pressed')).toBe('true')
  })

  it('정렬을 바꾸고 상세에 갔다가 뒤로 돌아와도 같은 정렬이다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    const router = await render()
    await sortChip('거래 많은 순').trigger('click')
    await flushPromises()
    await wrapper.get('a[href="/etf/000001"]').trigger('click')
    await flushPromises()
    router.back()
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/etfs?sort=tradeValue,desc')
    expect(sortChip('거래 많은 순').attributes('aria-pressed')).toBe('true')
    expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
      params: { page: 0, size: 20, sort: 'tradeValue,desc' },
      signal: expect.any(AbortSignal),
    })
  })

  it('거래 많은 순일 때만 행에 거래대금 열을 보여준다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
    await render()
    expect(wrapper.find('[data-cell="tradeValue"]').exists()).toBe(false)
    await sortChip('거래 많은 순').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-cell="tradeValue"]').text()).toContain('1,885억 원')
    await sortChip('수수료 싼 순').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-cell="tradeValue"]').exists()).toBe(false)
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
