import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin, focusManager, onlineManager } from '@tanstack/vue-query'
import { toValue, type MaybeRefOrGetter } from 'vue'
import { createMemoryHistory, createRouter, createWebHistory } from 'vue-router'
import { ApiError, http } from '@/shared/api'
import { trackHistoryRestore } from '@/shared/composables/useHistoryRestore'
import EtfListPage from './EtfListPage.vue'
import { appHeader } from '@/appHeader'

// 목록 요청만 세도록 AI 추천 카드는 대역으로 둔다. 카드의 추천 갱신 규칙은 useAiRecommendationCard.spec.ts가 본다
const refreshCard = vi.hoisted(() => vi.fn<() => Promise<unknown>>(() => Promise.resolve()))
/** 화면이 카드에 넘긴 검색 조건. 카드가 같은 q·drop·interpretationKey로 좁히는지 본다 (MVP-L10) */
const cardOptions = vi.hoisted(() => ({
  current: undefined as
    | {
        drop?: MaybeRefOrGetter<readonly string[]>
        interpretationKey?: () => string | undefined
      }
    | undefined,
}))
vi.mock('@/features/recommendation', async () => {
  const { ref } = await import('vue')
  return {
    AiRecommendationCardSection: { render: () => null },
    useAiRecommendationCard: (options: typeof cardOptions.current) => {
      cardOptions.current = options
      return {
        view: ref(null),
        resultPath: ref('/test/result'),
        isPending: ref(false),
        isError: ref(false),
        interpretationChanged: ref(false),
        retry: () => {},
        refresh: refreshCard,
      }
    },
  }
})

/** jsdom에는 IntersectionObserver가 없다. 목록 끝 표지를 지켜보는 것만 흉내 낸다 */
const watching = new Set<FakeIntersectionObserver>()
class FakeIntersectionObserver {
  target?: Element
  constructor(private readonly callback: IntersectionObserverCallback) {}
  observe(target: Element) {
    this.target = target
    watching.add(this)
  }
  unobserve() {}
  disconnect() {
    watching.delete(this)
  }
  takeRecords() {
    return []
  }
  show(isIntersecting: boolean) {
    const entry = { isIntersecting, target: this.target } as IntersectionObserverEntry
    this.callback([entry], this as unknown as IntersectionObserver)
  }
}

let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver)
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  watching.clear()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

/** 목록 끝까지 스크롤해 끝 표지가 화면에 들어온다 */
async function reachListEnd() {
  for (const observer of watching) observer.show(true)
  await flushPromises()
}

const rows = () => wrapper.findAll('ul[aria-label="ETF 목록"] > li')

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

async function render(path = '/etfs', history = createMemoryHistory()) {
  const router = createRouter({
    history,
    routes: [
      { path: '/etfs', component: EtfListPage },
      { path: '/etf/:ticker', component: { template: '<div>상세</div>' } },
    ],
  })
  trackHistoryRestore(router)
  await router.push(path)
  wrapper = mount(
    { template: '<RouterView />' },
    { global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }], appHeader] } },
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
  const searchSummary = () => wrapper.get('[aria-label="검색 결과 개수"]')
  const clearButton = () => wrapper.get('button[aria-label="검색 해제"]')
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

  describe('검색창 (MVP-S01)', () => {
    const searchBox = () => wrapper.get('header input[role="combobox"]')

    it('헤더에 ETF 검색창이 있다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      await render()
      expect(searchBox().attributes('aria-label')).toBe('ETF 이름이나 원하는 조건으로 검색')
    })

    it('입력만 하면 드롭다운만 조회하고 일반 목록은 다시 요청하지 않는다', async () => {
      const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      await render()
      await searchBox().trigger('focus')
      await searchBox().setValue('채권')
      await flushPromises()
      expect(get.mock.calls.map((c) => c[0])).toEqual([
        '/api/v1/etfs',
        '/api/v1/etfs/search-suggestions',
      ])
      expect(rows()).toHaveLength(1)
    })

    it('글자가 있는 채로 Enter를 누르면 주소에 검색어가 붙는다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      const router = await render()
      await searchBox().setValue('채권')
      await searchBox().trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권' })
    })

    it('주소에 검색어가 있으면 일반 목록을 그 검색어로 좁혀 요청한다 (MVP-S02)', async () => {
      const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect(get).toHaveBeenCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'relevance', q: '채권' },
        signal: expect.any(AbortSignal),
      })
    })

    it('목록 화면에서 검색하면 그 검색어로 일반 목록을 첫 페이지부터 다시 요청한다', async () => {
      const get = vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      await render()
      await searchBox().setValue('채권')
      await searchBox().trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'relevance', q: '채권' },
        signal: expect.any(AbortSignal),
      })
    })

    it('검색 중에 검색어를 비우고 Enter를 눌러도 실행된 검색은 그대로다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect((searchBox().element as HTMLInputElement).value).toBe('채권')
      await searchBox().setValue('')
      await searchBox().trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권' })
      expect(searchSummary().text()).toContain("'채권' 검색 결과 1개")
      expect(rows()).toHaveLength(1)
    })
  })

  describe('검색 중 목록 (MVP-S02)', () => {
    const searchBox = () => wrapper.get('header input[role="combobox"]')
    /** 검색창 드롭다운(5개) 조회는 빼고 일반 목록(20개) 조회의 파라미터만 모은다 */
    const listCalls = (get: { mock: { calls: unknown[][] } }) =>
      get.mock.calls
        .map((c) => (c[1] as { params: Record<string, unknown> }).params)
        .filter((params) => params.size === 20)
    async function search(term: string) {
      await searchBox().setValue(term)
      await searchBox().trigger('keydown', { key: 'Enter' })
      await flushPromises()
    }
    /** 검색어마다 응답을 정해 둔다. totalCount는 첫 페이지 개수와 다를 수 있다 */
    function respond(totalCount = 37) {
      return vi.spyOn(http, 'get').mockImplementation(async (_url, config) => {
        const params = config?.params as { page: number; size: number; q?: string }
        const items = params.q
          ? [
              { ...etf('000010', `테스트ETF ${params.q} 레버리지`), yieldMultiple: 2 },
              { ...etf('000011', `테스트ETF ${params.q} 인버스`), yieldMultiple: -1 },
            ]
          : [etf('000001', '테스트ETF 전체')]
        return {
          data: {
            items,
            baseDate: '2026-12-04',
            page: {
              number: params.page,
              size: params.size,
              hasNext: false,
              totalCount: params.q ? totalCount : 1,
            },
          },
        }
      })
    }

    it("검색 중이면 목록 상단에 ''OO' 검색 결과 N개 · ✕ 검색 해제'를 보여주고, N은 totalCount다", async () => {
      respond(37)
      await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect(searchSummary().text()).toContain("'채권' 검색 결과 37개")
      expect(clearButton().text()).toContain('✕')
      expect(clearButton().text()).toContain('검색 해제')
    })

    it('검색 중이 아니면 검색 결과 개수와 검색 해제를 보여주지 않는다', async () => {
      respond()
      await render()
      expect(wrapper.find('[aria-label="검색 결과 개수"]').exists()).toBe(false)
      expect(wrapper.find('button[aria-label="검색 해제"]').exists()).toBe(false)
    })

    it('검색하면 관련도순으로 요청하고 관련도순이 선택돼 있다', async () => {
      const get = respond()
      await render()
      await search('채권')
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q: '채권' })
      expect(sortChip('관련도순').attributes('aria-pressed')).toBe('true')
      expect(wrapper.text()).toContain('검색어와 가장 잘 맞는 ETF부터')
    })

    it('관련도순은 검색 중에만 정렬 선택지에 보인다', async () => {
      respond()
      const router = await render()
      const labels = () => wrapper.findAll('[aria-label="정렬"] button').map((b) => b.text())
      expect(labels()).not.toContain('관련도순')
      await router.push(`/etfs?q=${encodeURIComponent('채권')}`)
      await flushPromises()
      expect(labels()).toEqual([
        '관련도순',
        '투자금 많은 순',
        '수수료 싼 순',
        '최근 많이 오른 순',
        '거래 많은 순',
      ])
    })

    it('주소의 검색어가 공백뿐이면 검색 중으로 보지 않고 전체 목록을 순자산총액순으로 요청한다', async () => {
      const get = respond()
      await render(`/etfs?q=${encodeURIComponent('　 ')}`)
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'netAssets,desc' })
      expect(wrapper.find('[aria-label="검색 결과 개수"]').exists()).toBe(false)
      expect(sortChip('투자금 많은 순').attributes('aria-pressed')).toBe('true')
    })

    it('검색 중이 아니면 주소의 관련도순은 순자산총액순으로 요청한다', async () => {
      const get = respond()
      await render('/etfs?sort=relevance')
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'netAssets,desc' })
    })

    it('검색 중에 정렬을 바꾸면 검색어를 두고 그 정렬로 첫 페이지부터 요청한다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권', sort: 'totalFee,asc' })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'totalFee,asc', q: '채권' })
      expect(rows()).toHaveLength(2)
    })

    it('검색 중에 투자금 많은 순을 고르면 주소에 정렬을 남기고, 관련도순으로 돌아오면 뺀다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      await sortChip('투자금 많은 순').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권', sort: 'netAssets,desc' })
      expect(listCalls(get).at(-1)).toEqual({
        page: 0,
        size: 20,
        sort: 'netAssets,desc',
        q: '채권',
      })
      await sortChip('관련도순').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권' })
    })

    it('다른 정렬로 바꾼 뒤 새 검색어로 검색하면 관련도순으로 돌아간다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}&sort=tradeValue,desc`)
      await search('금')
      expect(router.currentRoute.value.query).toEqual({ q: '금' })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q: '금' })
      expect(sortChip('관련도순').attributes('aria-pressed')).toBe('true')
    })

    it('✕를 누르면 검색어를 빼고 전체 목록을 순자산총액순으로 첫 페이지부터 요청한다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      await clearButton().trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'netAssets,desc' })
      expect(sortChip('투자금 많은 순').attributes('aria-pressed')).toBe('true')
      expect(rows()).toHaveLength(1)
      expect((searchBox().element as HTMLInputElement).value).toBe('')
    })

    it('관련도순이 아닌 정렬로 검색 중에 해제하면 그 정렬을 유지한다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}&sort=totalFee,asc`)
      await clearButton().trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ sort: 'totalFee,asc' })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'totalFee,asc' })
    })

    it('검색 중 투자금 많은 순으로 해제하면 주소에 기본 정렬 쿼리를 남기지 않는다', async () => {
      respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}&sort=netAssets,desc`)
      await clearButton().trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
    })

    it('주소의 검색어와 정렬로 들어오면(새로고침) 그대로 요청하고 선택해 둔다', async () => {
      const get = respond()
      await render(`/etfs?q=${encodeURIComponent('채권')}&sort=changeRate,desc`)
      expect(listCalls(get)).toEqual([{ page: 0, size: 20, sort: 'changeRate,desc', q: '채권' }])
      expect(sortChip('최근 많이 오른 순').attributes('aria-pressed')).toBe('true')
      expect(searchSummary().text()).toContain("'채권' 검색 결과")
    })

    it('검색 중에 정렬을 바꾸고 상세에 갔다가 돌아와도 같은 검색어와 정렬이다', async () => {
      respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      await sortChip('거래 많은 순').trigger('click')
      await flushPromises()
      await wrapper.get('a[href="/etf/000010"]').trigger('click')
      await flushPromises()
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권', sort: 'tradeValue,desc' })
      expect(sortChip('거래 많은 순').attributes('aria-pressed')).toBe('true')
      expect(searchSummary().text()).toContain("'채권' 검색 결과 37개")
    })

    it('검색 해제는 기록을 하나 쌓고, 뒤로가기로 검색 중 목록에 돌아오면 다시 조회하지 않는다', async () => {
      const get = respond()
      const router = await render(`/etfs?q=${encodeURIComponent('채권')}`)
      await clearButton().trigger('click')
      await flushPromises()
      const calls = listCalls(get).length
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '채권' })
      expect(listCalls(get)).toHaveLength(calls)
      expect(searchSummary().text()).toContain("'채권' 검색 결과 37개")
    })

    it('전체 목록에서 검색한 뒤 뒤로가기로 돌아오면 전체 목록 스냅샷을 다시 조회하지 않는다', async () => {
      const get = respond()
      const router = await render()
      await search('채권')
      const calls = listCalls(get).length
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
      expect(listCalls(get)).toHaveLength(calls)
      expect(wrapper.text()).toContain('테스트ETF 전체')
      expect(wrapper.find('[aria-label="검색 결과 개수"]').exists()).toBe(false)
    })

    it('검색 중 정렬 변경은 기록을 쌓지 않는다', async () => {
      respond()
      const router = await render()
      await search('채권')
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
    })

    it("검색 중 목록의 행은 레버리지·인버스 배지와 'OO월 OO일 종가 기준'을 보여준다", async () => {
      respond()
      await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect(rows()[0]!.text()).toContain('레버리지')
      expect(rows()[1]!.text()).toContain('인버스')
      expect(wrapper.text()).toContain('12월 4일 종가 기준')
    })

    it('검색 결과가 0개면 목록 자리에 결과 없음 안내를 보여준다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(page([]))
      await render(`/etfs?q=${encodeURIComponent('없는종목')}`)
      expect(searchSummary().text()).toContain("'없는종목' 검색 결과 0개")
      expect(wrapper.text()).toContain('검색 결과가 없어요')
      expect(wrapper.text()).toContain('종목명이나 종목코드 6자리로 찾아보세요')
      expect(wrapper.text()).not.toContain('아직 보여줄 ETF가 없어요')
    })

    it('검색 조회가 실패하면 결과 없음이 아니라 다시 시도를 보여준다', async () => {
      vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
      await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect(wrapper.text()).toContain('다시 시도')
      expect(wrapper.text()).not.toContain('검색 결과가 없어요')
    })
  })

  describe('자연어 검색 (MVP-L10)', () => {
    const q = '배당 많이 주는 반도체'
    const at = `/etfs?q=${encodeURIComponent(q)}`
    const listCalls = (get: { mock: { calls: unknown[][] } }) =>
      get.mock.calls
        .map((c) => (c[1] as { params: Record<string, unknown> }).params)
        .filter((params) => params.size === 20)
    const chips = () =>
      wrapper.findAll('[aria-label="해석 조건"] li').map((li) => li.text().replace(/\s+/g, ' '))
    const dropButton = (label: string) => wrapper.get(`button[aria-label="${label} 조건 빼기"]`)
    const changedNotice = () => wrapper.find('[role="status"][aria-label="검색 결과 바뀜 안내"]')
    const interpretationChanged = new ApiError(409, 'ETF_SEARCH_INTERPRETATION_CHANGED', [])
    const ALL = [
      { key: 'theme', value: '반도체' },
      { key: 'distributionRate', value: null },
    ] as const

    /**
     * 자연어 검색을 하는 서버. 키를 보냈는데 지금 해석의 키와 다르면 409다.
     * reinterpret로 해석(키)을 바꾼다. 두 페이지(40개)를 돌려준다
     */
    function server({
      intent = 'ETF_SEARCH',
      hasRemainingMeaning = false,
      failWith,
    }: {
      intent?: 'ETF_SEARCH' | 'OTHER'
      hasRemainingMeaning?: boolean
      failWith?: ApiError
    } = {}) {
      let key = 'key-1'
      let published = '2026-12-04'
      const get = vi.spyOn(http, 'get').mockImplementation(async (url, config) => {
        const params = config?.params as {
          page: number
          q?: string
          drop?: string
          interpretationKey?: string
          baseDate?: string
        }
        if (url !== '/api/v1/etfs') return { data: { items: [], baseDate: null, page: {} } }
        if (failWith && params.q) throw failWith
        // 기준일 바뀜은 검색어를 해석하기 전에 판단한다 (MVP-L10 보충: 좁히기와 정렬)
        if (params.baseDate && params.baseDate !== published) {
          throw new ApiError(409, 'ETF_LIST_BASE_DATE_CHANGED', [])
        }
        if (params.interpretationKey && params.interpretationKey !== key)
          throw interpretationChanged
        const dropped = params.drop?.split(',') ?? []
        const ticker = (n: number) => String(params.page * 20 + n).padStart(6, '0')
        return {
          data: {
            items: Array.from({ length: 20 }, (_, i) => ({
              ...etf(ticker(i + 1), `테스트ETF ${ticker(i + 1)}`),
              matchType: params.q ? 'SEMANTIC' : null,
            })),
            baseDate: published,
            page: { number: params.page, size: 20, hasNext: params.page === 0, totalCount: 40 },
            searchInterpretation: params.q
              ? {
                  searchIntent: intent,
                  conditions: intent === 'OTHER' ? [] : ALL.filter((c) => !dropped.includes(c.key)),
                  hasRemainingMeaning,
                  interpretationKey: key,
                }
              : null,
          },
        }
      })
      return {
        get,
        reinterpret: () => (key = 'key-2'),
        publish: (date: string) => (published = date),
      }
    }

    it("자연어 검색 결과면 상단에 ''OO' 뜻으로 찾은 결과 N개'와 해석 조건 칩을 보여준다", async () => {
      server()
      await render(at)
      expect(searchSummary().text()).toContain(`'${q}' 뜻으로 찾은 결과 40개`)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
      expect(clearButton().text()).toContain('검색 해제')
    })

    it('종목 검색 결과면 상단 문구와 칩이 바뀌지 않는다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(page([etf('000001', '테스트ETF 채권')]))
      await render(`/etfs?q=${encodeURIComponent('채권')}`)
      expect(searchSummary().text()).toContain("'채권' 검색 결과 1개")
      expect(wrapper.find('[aria-label="해석 조건"]').exists()).toBe(false)
    })

    it('칩 ✕를 누르면 URL에 drop을 더하고 이전 응답의 키로 그 조건을 뺀 목록을 다시 요청한다', async () => {
      const { get } = server()
      const router = await render(at)
      await dropButton('반도체').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q, drop: 'theme' })
      expect(listCalls(get).at(-1)).toEqual({
        page: 0,
        size: 20,
        sort: 'relevance',
        q,
        drop: 'theme',
        interpretationKey: 'key-1',
      })
      expect(chips()).toEqual(['분배율 높은 순 ✕'])
    })

    it('칩 ✕를 누르면 추천 카드도 같은 drop과 이전 응답의 키로 다시 고른다', async () => {
      server()
      await render(at)
      expect(toValue(cardOptions.current?.drop)).toEqual([])
      await dropButton('반도체').trigger('click')
      await flushPromises()
      expect(toValue(cardOptions.current?.drop)).toEqual(['theme'])
      expect(cardOptions.current?.interpretationKey?.()).toBe('key-1')
    })

    it('정렬만 바꾼 요청과 다음 페이지에도 이전 응답의 키를 보낸다', async () => {
      const { get } = server()
      const router = await render(`${at}&drop=theme`)
      expect(listCalls(get).at(-1)).toEqual({
        page: 0,
        size: 20,
        sort: 'relevance',
        q,
        drop: 'theme',
      })
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q, drop: 'theme', sort: 'totalFee,asc' })
      expect(listCalls(get).at(-1)).toEqual({
        page: 0,
        size: 20,
        sort: 'totalFee,asc',
        q,
        drop: 'theme',
        interpretationKey: 'key-1',
      })
      await reachListEnd()
      expect(listCalls(get).at(-1)).toEqual({
        page: 1,
        size: 20,
        sort: 'totalFee,asc',
        q,
        drop: 'theme',
        baseDate: '2026-12-04',
        interpretationKey: 'key-1',
      })
      expect(rows()).toHaveLength(40)
    })

    it('주소의 drop과 정렬로 들어오면(새로고침) 키 없이 그대로 요청하고 뺀 칩은 보이지 않는다', async () => {
      const { get } = server()
      await render(`${at}&drop=theme&sort=totalFee,asc`)
      expect(listCalls(get)).toEqual([
        { page: 0, size: 20, sort: 'totalFee,asc', q, drop: 'theme' },
      ])
      expect(chips()).toEqual(['분배율 높은 순 ✕'])
      expect(sortChip('수수료 싼 순').attributes('aria-pressed')).toBe('true')
    })

    it('칩 ✕는 기록을 쌓고, 뒤로가기로 돌아오면 다시 조회하지 않고 뺀 조건이 돌아온다', async () => {
      const { get } = server()
      const router = await render(at)
      await dropButton('반도체').trigger('click')
      await flushPromises()
      const calls = listCalls(get).length
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(listCalls(get)).toHaveLength(calls)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
      router.forward()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q, drop: 'theme' })
      expect(chips()).toEqual(['분배율 높은 순 ✕'])
    })

    it('새로 검색하면 drop을 빼고 키 없이 요청한다', async () => {
      const { get } = server()
      const router = await render(`${at}&drop=theme`)
      const box = wrapper.get('header input[role="combobox"]')
      await box.setValue(q)
      await box.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q })
    })

    it('검색을 해제하면 drop을 뺀다', async () => {
      server()
      const router = await render(`${at}&drop=theme`)
      await clearButton().trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
    })

    it("칩을 모두 뺐고 남은 의미가 없으면 '조건을 모두 뺐어요 · 검색 해제'를 보여준다", async () => {
      server({ hasRemainingMeaning: false })
      const router = await render(at)
      await dropButton('반도체').trigger('click')
      await flushPromises()
      await dropButton('분배율 높은 순').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q, drop: 'theme,distributionRate' })
      expect(searchSummary().text()).toContain('조건을 모두 뺐어요')
      expect(clearButton().text()).toContain('검색 해제')
      await clearButton().trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({})
    })

    it('칩을 모두 뺐어도 남은 의미가 있으면 유사도로 좁힌 결과 개수를 보여준다', async () => {
      server({ hasRemainingMeaning: true })
      await render(`${at}&drop=theme,distributionRate`)
      expect(searchSummary().text()).toContain(`'${q}' 뜻으로 찾은 결과 40개`)
      expect(wrapper.text()).not.toContain('조건을 모두 뺐어요')
      expect(rows()).toHaveLength(20)
    })

    it("칩 ✕ 요청이 해석 바뀜(409)이면 '검색 결과가 바뀌었어요 · 새로 보기'를 보여주고, 누르면 drop 없이 처음부터 다시 검색한다", async () => {
      const { get, reinterpret } = server()
      const router = await render(at)
      reinterpret()
      await dropButton('반도체').trigger('click')
      await flushPromises()
      expect(changedNotice().text()).toContain('검색 결과가 바뀌었어요')
      expect(wrapper.find('[role="alert"]').exists()).toBe(false)
      // 보이던 화면(목록·상단 칩)을 한 덩어리로 그대로 둔다
      expect(rows()).toHaveLength(20)
      expect(searchSummary().text()).toContain(`'${q}' 뜻으로 찾은 결과 40개`)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
      refreshCard.mockClear()
      await changedNotice().get('button').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q })
      expect(changedNotice().exists()).toBe(false)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
    })

    it("다음 페이지가 해석 바뀜(409)이면 더 붙이지 않고 '새로 보기'를 보여주며, 누르면 첫 페이지부터 키 없이 다시 조회한다", async () => {
      const { get, reinterpret } = server()
      const router = await render(at)
      reinterpret()
      await reachListEnd()
      expect(rows()).toHaveLength(20)
      expect(changedNotice().text()).toContain('검색 결과가 바뀌었어요')
      expect(wrapper.find('[aria-label="더 불러오기 실패"]').exists()).toBe(false)
      await reachListEnd()
      const calls = listCalls(get).length

      refreshCard.mockClear()
      await changedNotice().get('button').trigger('click')
      await flushPromises()
      expect(listCalls(get)).toHaveLength(calls + 1)
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q })
      expect(refreshCard).toHaveBeenCalledTimes(1)
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(changedNotice().exists()).toBe(false)
      await reachListEnd()
      expect(rows()).toHaveLength(40)
    })

    it("정렬 변경 요청이 해석 바뀜(409)이면 보이던 목록을 두고 '새로 보기'를 보여준다", async () => {
      const { reinterpret } = server()
      await render(at)
      reinterpret()
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      expect(changedNotice().text()).toContain('검색 결과가 바뀌었어요')
      expect(rows()).toHaveLength(20)
      await reachListEnd()
      expect(rows()).toHaveLength(20)
    })

    it('칩 ✕가 409인 채로 정렬을 바꿔 또 409여도 마지막으로 보인 목록과 칩을 그대로 둔다', async () => {
      const { reinterpret } = server()
      await render(at)
      reinterpret()
      await dropButton('반도체').trigger('click')
      await flushPromises()
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      expect(changedNotice().text()).toContain('검색 결과가 바뀌었어요')
      expect(rows()).toHaveLength(20)
      expect(searchSummary().text()).toContain(`'${q}' 뜻으로 찾은 결과 40개`)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
    })

    it('뒤로가기로 돌아왔는데 복원할 목록이 없으면 떠난 기록의 해석 키 없이 첫 페이지부터 다시 조회한다', async () => {
      const { get, reinterpret } = server()
      const router = await render(at)
      await dropButton('반도체').trigger('click')
      await flushPromises()
      queries.removeQueries({ queryKey: ['etf', 'list'] })
      reinterpret()
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q })
      expect(changedNotice().exists()).toBe(false)
      expect(chips()).toEqual(['반도체 ✕', '분배율 높은 순 ✕'])
    })

    it("새 종가 '새로 보기'는 새 조회라 해석 키를 보내지 않는다", async () => {
      const { get, reinterpret, publish } = server()
      await render(at)
      reinterpret()
      publish('2026-12-05')
      await reachListEnd()
      const notice = wrapper.get('[role="status"][aria-label="새 종가 안내"]')
      await notice.get('button').trigger('click')
      await flushPromises()
      expect(listCalls(get).at(-1)).toEqual({ page: 0, size: 20, sort: 'relevance', q })
      expect(changedNotice().exists()).toBe(false)
      expect(wrapper.text()).toContain('12월 5일 종가 기준')
    })

    it("searchIntent가 OTHER면 전체 목록 위에 'ETF를 찾는 검색만 할 수 있어요'와 검색창 예시를 보여준다", async () => {
      server({ intent: 'OTHER' })
      const router = await render(`/etfs?q=${encodeURIComponent('ETF가 뭐야?')}`)
      const notice = wrapper.get('[aria-label="검색 안내"]')
      expect(notice.text()).toContain('ETF를 찾는 검색만 할 수 있어요')
      expect(notice.text()).toContain('배당 많이 주는 반도체')
      expect(notice.get('a').attributes('href')).toBe(
        router.resolve({ path: '/etfs', query: { q: '배당 많이 주는 반도체' } }).href,
      )
      expect(wrapper.find('[aria-label="해석 조건"]').exists()).toBe(false)
      expect(rows()).toHaveLength(20)
    })

    it('GMS가 실패(502)하면 결과 없음이 아니라 검색 실패와 다시 시도를 보여준다', async () => {
      const { get } = server({ failWith: new ApiError(502, 'EXTERNAL_SERVICE_ERROR', []) })
      await render(at)
      expect(wrapper.get('[role="alert"]').text()).toContain('다시 시도')
      expect(wrapper.text()).not.toContain('검색 결과가 없어요')
      const calls = listCalls(get).length
      await wrapper.get('[role="alert"] button').trigger('click')
      await flushPromises()
      expect(listCalls(get)).toHaveLength(calls + 1)
    })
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

  // 무한 스크롤 (MVP-L02)
  describe('무한 스크롤', () => {
    const tickers = (from: number, count: number) =>
      Array.from({ length: count }, (_, i) => {
        const ticker = String(from + i).padStart(6, '0')
        return etf(ticker, `테스트ETF ${ticker}`)
      })
    /** page 번호마다 응답을 정해 둔다. 없는 page는 마지막 빈 페이지다 */
    function respond(
      pages: Record<number, { items: unknown[]; hasNext: boolean; baseDate?: string }>,
    ) {
      return vi.spyOn(http, 'get').mockImplementation(async (_url, config) => {
        const { page: number } = (config?.params ?? {}) as { page: number }
        const found = pages[number] ?? { items: [], hasNext: false }
        return {
          data: {
            items: found.items,
            baseDate: found.baseDate ?? '2026-12-04',
            page: { number, size: 20, hasNext: found.hasNext, totalCount: 40 },
          },
        }
      })
    }

    it('목록 끝에 닿으면 다음 페이지를 첫 페이지 기준일과 함께 요청해 뒤에 붙인다', async () => {
      const get = respond({
        0: { items: tickers(1, 20), hasNext: true },
        1: { items: tickers(21, 20), hasNext: false },
      })
      await render()
      expect(rows()).toHaveLength(20)
      await reachListEnd()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 1, size: 20, sort: 'netAssets,desc', baseDate: '2026-12-04' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(40)
      expect(wrapper.text()).toContain('테스트ETF 000040')
    })

    it('hasNext가 false면 목록 끝에 닿아도 더 요청하지 않는다', async () => {
      const get = respond({
        0: { items: tickers(1, 20), hasNext: true },
        1: { items: tickers(21, 20), hasNext: false },
      })
      await render()
      await reachListEnd()
      await reachListEnd()
      expect(get).toHaveBeenCalledTimes(2)
    })

    it('다음 페이지에 이미 받은 종목코드가 오면 한 번만 보인다', async () => {
      respond({
        0: { items: tickers(1, 20), hasNext: true },
        1: { items: [...tickers(20, 1), ...tickers(21, 5)], hasNext: false },
      })
      await render()
      await reachListEnd()
      expect(rows()).toHaveLength(25)
      expect(wrapper.findAll('a[href="/etf/000020"]')).toHaveLength(1)
    })

    // 기준일 확인 (API 규약, ADR 0013 보완)
    const baseDateChanged = new ApiError(409, 'ETF_LIST_BASE_DATE_CHANGED', [])
    const newPriceNotice = () => wrapper.find('[role="status"][aria-label="새 종가 안내"]')

    /** 두 페이지(40개)를 가진 서버. publish로 새 종가를 공개하면 이전 기준일로 온 다음 페이지 요청은 409다 */
    function server(initialBaseDate: string | null = '2026-12-04') {
      let published = initialBaseDate
      const get = vi.spyOn(http, 'get').mockImplementation(async (_url, config) => {
        const params = config?.params as { page: number; baseDate?: string }
        if (params.baseDate && params.baseDate !== published) throw baseDateChanged
        return {
          data: {
            items: tickers(params.page * 20 + 1, 20),
            baseDate: published,
            page: { number: params.page, size: 20, hasNext: params.page === 0, totalCount: 40 },
          },
        }
      })
      return { get, publish: (date: string) => (published = date) }
    }

    it('아직 종가가 공개되지 않은 동안에는 기준일 없는 페이지를 이어 붙인다', async () => {
      const { get } = server(null)
      await render()
      await reachListEnd()
      expect(rows()).toHaveLength(40)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 1, size: 20, sort: 'netAssets,desc' },
        signal: expect.any(AbortSignal),
      })
      expect(newPriceNotice().exists()).toBe(false)
    })

    it('종가 미공개 목록에 첫 종가가 공개되면 다음 페이지를 붙이지 않고 새로 보기를 기다린다', async () => {
      const { get, publish } = server(null)
      await render()
      publish('2026-12-05')
      await reachListEnd()
      expect(rows()).toHaveLength(20)
      expect(wrapper.text()).not.toContain('종가 기준')
      expect(newPriceNotice().text()).toContain('새 종가가 나왔어요')
      expect(wrapper.find('[aria-label="더 불러오기 실패"]').exists()).toBe(false)
      await reachListEnd()
      expect(get).toHaveBeenCalledTimes(2)

      await newPriceNotice().get('button').trigger('click')
      await flushPromises()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'netAssets,desc' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(20)
      expect(wrapper.text()).toContain('12월 5일 종가 기준')
      expect(newPriceNotice().exists()).toBe(false)
      await reachListEnd()
      expect(rows()).toHaveLength(40)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 1, size: 20, sort: 'netAssets,desc', baseDate: '2026-12-05' },
        signal: expect.any(AbortSignal),
      })
    })

    it("다음 페이지에서 기준일 바뀜 응답을 받으면 더 붙이지 않고 '새 종가가 나왔어요 · 새로 보기'를 보여준다", async () => {
      const { get, publish } = server()
      await render()
      publish('2026-12-05')
      await reachListEnd()
      expect(rows()).toHaveLength(20)
      expect(wrapper.text()).toContain('12월 4일 종가 기준')
      expect(wrapper.find('[role="alert"]').exists()).toBe(false)
      expect(newPriceNotice().text()).toContain('새 종가가 나왔어요')
      expect(newPriceNotice().get('button').text()).toBe('새로 보기')

      await reachListEnd()
      expect(get).toHaveBeenCalledTimes(2)
    })

    it("'새로 보기'를 누르면 첫 페이지부터 기준일 없이 다시 조회한다", async () => {
      const { get, publish } = server()
      await render()
      publish('2026-12-05')
      await reachListEnd()
      await newPriceNotice().get('button').trigger('click')
      await flushPromises()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'netAssets,desc' },
        signal: expect.any(AbortSignal),
      })
      expect(wrapper.text()).toContain('12월 5일 종가 기준')
      expect(newPriceNotice().exists()).toBe(false)
      expect(rows()).toHaveLength(20)
    })

    it('검색 중에도 끝까지 스크롤하면 검색어를 붙여 다음 페이지를 이어 붙인다', async () => {
      const { get } = server()
      await render(`/etfs?q=${encodeURIComponent('테스트')}`)
      await reachListEnd()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 1, size: 20, sort: 'relevance', q: '테스트', baseDate: '2026-12-04' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(40)
    })

    it("검색 중 '새로 보기'는 검색어를 두고 첫 페이지부터 다시 조회한다", async () => {
      const { get, publish } = server()
      const router = await render(`/etfs?q=${encodeURIComponent('테스트')}`)
      publish('2026-12-05')
      await reachListEnd()
      expect(newPriceNotice().text()).toContain('새 종가가 나왔어요')
      await newPriceNotice().get('button').trigger('click')
      await flushPromises()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'relevance', q: '테스트' },
        signal: expect.any(AbortSignal),
      })
      expect(router.currentRoute.value.query).toEqual({ q: '테스트' })
      expect(wrapper.text()).toContain('12월 5일 종가 기준')
    })

    it("검색 중 '새로 보기'는 AI 추천 카드도 함께 다시 조회한다 (MVP-L06)", async () => {
      const { publish } = server()
      await render(`/etfs?q=${encodeURIComponent('테스트')}`)
      refreshCard.mockClear()
      publish('2026-12-05')
      await reachListEnd()
      await newPriceNotice().get('button').trigger('click')
      await flushPromises()
      expect(refreshCard).toHaveBeenCalledTimes(1)
    })

    // 목록 갱신 (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신)
    it('목록에 다시 들어오면 불러온 페이지를 버리고 첫 페이지부터 다시 조회한다', async () => {
      const { get } = server()
      const router = await render()
      await reachListEnd()
      expect(rows()).toHaveLength(40)
      await router.push('/etf/000001')
      await router.push('/etfs')
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(3)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'netAssets,desc' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(20)
    })

    it('정렬을 바꿨다가 돌아오면 그 정렬의 첫 페이지부터 다시 조회한다', async () => {
      const { get } = server()
      await render()
      await reachListEnd()
      await sortChip('수수료 싼 순').trigger('click')
      await flushPromises()
      await sortChip('투자금 많은 순').trigger('click')
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(4)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'netAssets,desc' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(20)
    })

    it('목록이 보이는 중에 다음 페이지 조회가 실패해도 목록을 두고 다시 시도를 보여준다', async () => {
      const { get } = server()
      await render()
      get.mockRejectedValueOnce(new ApiError(503, 'UNKNOWN', []))
      await reachListEnd()
      expect(rows()).toHaveLength(20)
      expect(wrapper.find('[role="alert"]').exists()).toBe(false)
      const notice = wrapper.get('[role="status"][aria-label="더 불러오기 실패"]')
      expect(notice.text()).toContain('목록을 더 불러오지 못했어요')

      await reachListEnd()
      expect(get).toHaveBeenCalledTimes(2)
      await notice.get('button').trigger('click')
      await flushPromises()
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 1, size: 20, sort: 'netAssets,desc', baseDate: '2026-12-04' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(40)
    })

    // 뒤로·앞으로가기는 목록 갱신이 아니다
    it.each(['같은 정렬 재선택', '다른 화면 이동'] as const)(
      '지연 로딩 중 %s 후 이전 이동이 취소돼도 목록 스냅샷을 복원한다',
      async (nextNavigation) => {
        const { get } = server()
        const router = await render()
        await reachListEnd()
        let resolve!: (component: { template: string }) => void
        const promise = new Promise<{ template: string }>((done) => {
          resolve = done
        })
        const loader = vi.fn<() => Promise<{ template: string }>>(() => promise)
        router.addRoute({ path: '/community', component: loader })
        const pending = router.push('/community')
        await flushPromises()
        expect(loader).toHaveBeenCalledTimes(1)
        if (nextNavigation === '같은 정렬 재선택') {
          await sortChip('투자금 많은 순').trigger('click')
          await flushPromises()
        } else {
          await router.push('/etf/000001')
        }
        resolve({ template: '<div>커뮤니티</div>' })
        await pending
        await flushPromises()
        if (nextNavigation === '같은 정렬 재선택') await router.push('/community')
        router.back()
        await flushPromises()
        expect(rows()).toHaveLength(40)
        expect(get).toHaveBeenCalledTimes(2)
      },
    )

    it('이미 선택된 정렬을 다시 눌러도 뒤로가기에서 불러온 페이지를 복원한다', async () => {
      const { get } = server()
      const router = await render()
      await reachListEnd()
      for (let attempt = 0; attempt < 2; attempt++) {
        await sortChip('투자금 많은 순').trigger('click')
        await flushPromises()
        await router.push('/etf/000001')
        router.back()
        await flushPromises()
        expect(rows()).toHaveLength(40)
        expect(get).toHaveBeenCalledTimes(2)
      }
    })

    it('네이티브 본문 해시 기록에 돌아오면 이전 기록의 캐시를 쓰지 않는다', async () => {
      const previousUrl = window.location.href
      const previousState = window.history.state
      window.history.replaceState(null, '', '/etfs')
      const history = createWebHistory()
      try {
        const { get } = server()
        const router = await render('/etfs', history)
        await reachListEnd()
        window.location.hash = 'main'
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs#main'))
        expect(get).toHaveBeenCalledTimes(2)
        await router.push('/etf/000001')
        router.back()
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs#main'))
        await flushPromises()
        expect(get).toHaveBeenCalledTimes(3)
        expect(rows()).toHaveLength(20)
      } finally {
        history.destroy()
        window.history.replaceState(previousState, '', previousUrl)
      }
    })

    it('다른 방문 기록의 캐시가 남으면 이전 기록 복원 시 첫 페이지부터 다시 조회한다', async () => {
      const { get, publish } = server()
      const router = await render('/etfs?sort=totalFee,asc')
      await reachListEnd()
      await router.push('/etf/000001')
      publish('2026-12-05')
      await router.push('/etfs?sort=totalFee,asc')
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(3)
      router.back()
      await flushPromises()
      publish('2026-12-06')
      router.back()
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(4)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'totalFee,asc' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(20)
      expect(wrapper.text()).toContain('12월 6일 종가 기준')
      await router.push('/etf/000001')
      router.back()
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(4)
    })

    it('목록 화면에서 검색한 뒤 상세에 갔다가 뒤로가기로 돌아오면 검색 목록을 다시 조회하지 않는다', async () => {
      const { get } = server()
      const router = await render()
      await wrapper.get('header input[role="combobox"]').setValue('테스트')
      await wrapper.get('header input[role="combobox"]').trigger('keydown', { key: 'Enter' })
      await flushPromises()
      await reachListEnd()
      expect(rows()).toHaveLength(40)
      // 검색창 드롭다운(5개) 조회는 빼고 일반 목록(20개) 조회만 센다
      const listCalls = () =>
        get.mock.calls.filter((c) => (c[1] as { params: { size: number } }).params.size === 20)
          .length
      const calls = listCalls()
      await router.push('/etf/000001')
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '테스트' })
      expect(listCalls()).toBe(calls)
      expect(rows()).toHaveLength(40)
    })

    it('검색 A에서 검색 B로 바꾼 뒤 뒤로가기로 돌아오면 A에서 불러온 목록을 다시 조회하지 않는다', async () => {
      const { get } = server()
      const router = await render(`/etfs?q=${encodeURIComponent('가')}`)
      await reachListEnd()
      expect(rows()).toHaveLength(40)
      const listCalls = () =>
        get.mock.calls.filter((c) => (c[1] as { params: { size: number } }).params.size === 20)
          .length
      const box = wrapper.get('header input[role="combobox"]')
      await box.setValue('나')
      await box.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '나' })
      const calls = listCalls()
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q: '가' })
      expect(listCalls()).toBe(calls)
      expect(rows()).toHaveLength(40)
    })

    it('상세에서 뒤로가기로 돌아오면 불러온 페이지와 기준일을 그대로 두고 다시 조회하지 않는다', async () => {
      const { get, publish } = server()
      const router = await render()
      await reachListEnd()
      await wrapper.get('a[href="/etf/000025"]').trigger('click')
      await flushPromises()
      publish('2026-12-05')
      router.back()
      await flushPromises()
      expect(router.currentRoute.value.fullPath).toBe('/etfs')
      expect(get).toHaveBeenCalledTimes(2)
      expect(rows()).toHaveLength(40)
      expect(wrapper.text()).toContain('12월 4일 종가 기준')
    })

    it('상세에 오래 머물다 뒤로가기로 돌아와도 불러온 페이지를 그대로 둔다', async () => {
      const { get, publish } = server()
      const router = await render()
      await reachListEnd()
      // 목록을 떠날 때 걸리는 캐시 정리 타이머를 1시간 앞당긴다
      vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
      await wrapper.get('a[href="/etf/000025"]').trigger('click')
      await vi.runAllTimersAsync()
      vi.advanceTimersByTime(60 * 60 * 1000)
      vi.useRealTimers()
      publish('2026-12-05')
      router.back()
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(2)
      expect(rows()).toHaveLength(40)
      expect(wrapper.text()).toContain('12월 4일 종가 기준')
    })

    it('뒤로가기로 돌아왔는데 복원할 목록이 없으면 URL의 정렬로 첫 페이지부터 다시 조회한다', async () => {
      const { get } = server()
      const router = await render('/etfs?sort=totalFee,asc')
      await wrapper.get('a[href="/etf/000001"]').trigger('click')
      await flushPromises()
      queries.clear()
      router.back()
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(2)
      expect(get).toHaveBeenLastCalledWith('/api/v1/etfs', {
        params: { page: 0, size: 20, sort: 'totalFee,asc' },
        signal: expect.any(AbortSignal),
      })
      expect(rows()).toHaveLength(20)
    })
  })

  it('조회가 실패하면 다시 시도를 보여준다', async () => {
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
    await render()
    expect(wrapper.text()).toContain('다시 시도')
  })
})
