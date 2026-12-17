import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { http } from '@/shared/api'
import EtfSearchBox from './EtfSearchBox.vue'
import { NATURAL_LANGUAGE_SEARCH_EXAMPLES } from '../naturalLanguageSearchExamples'

const etf = (ticker: string, name: string, yieldMultiple: number | null = 1) => ({
  ticker,
  name,
  assetClass: 'STOCK' as const,
  region: 'US' as const,
  yieldMultiple,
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
const FIVE = [
  etf('000001', '테스트ETF 미국대표'),
  etf('000002', '테스트ETF 미국 레버리지', 2),
  etf('000003', '테스트ETF 미국 인버스', -1),
  etf('000004', '테스트ETF 미국배당'),
  etf('000005', '테스트ETF 미국기술'),
]
const result = (items: unknown[], totalCount = items.length) => ({
  data: {
    items,
    baseDate: '2026-12-04',
    page: { number: 0, size: 5, hasNext: totalCount > 5, totalCount },
  },
})

let wrapper: VueWrapper
let router: Router
let queries: QueryClient
beforeEach(() => {
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
})

async function render(path = '/etfs') {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/etfs', component: { template: '<div />' } },
      { path: '/etf/:ticker', component: { template: '<div />' } },
    ],
  })
  await router.push(path)
  wrapper = mount(EtfSearchBox, {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
    attachTo: document.body,
  })
  await flushPromises()
  return wrapper.get('input')
}

async function type(value: string) {
  const input = wrapper.get('input')
  await input.trigger('focus')
  await input.setValue(value)
  await flushPromises()
}

const searchCalls = (get: { mock: { calls: unknown[][] } }) =>
  get.mock.calls.map((call) => (call[1] as { params: Record<string, unknown> }).params)

describe('EtfSearchBox (MVP-S01)', () => {
  it('입력하면 기다리지 않고 종목 검색 전용 후보 API로 바로 요청한다 (자연어 검색은 하지 않는다)', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    await render()
    await type('미국')
    expect(get.mock.calls.map((call) => call[0])).toEqual(['/api/v1/etfs/search-suggestions'])
    expect(searchCalls(get)).toEqual([{ q: '미국' }])
    expect(wrapper.findAll('[role="option"]')).toHaveLength(5)
  })

  it('입력이 바뀌면 이전 요청을 취소하고, 늦게 온 이전 응답은 현재 드롭다운을 덮지 않는다', async () => {
    const pending: { q: string; signal: AbortSignal; resolve: (v: unknown) => void }[] = []
    vi.spyOn(http, 'get').mockImplementation(
      (_url, config) =>
        new Promise((resolve) => {
          const { params, signal } = config as { params: { q: string }; signal: AbortSignal }
          pending.push({ q: params.q, signal, resolve })
        }),
    )
    await render()
    await type('미')
    await type('미국배당')
    const [first, second] = pending
    expect(first!.signal.aborted).toBe(true)

    second!.resolve(result([etf('000004', '테스트ETF 미국배당')]))
    await flushPromises()
    first!.resolve(result(FIVE))
    await flushPromises()

    const options = wrapper.findAll('[role="option"]')
    expect(options).toHaveLength(1)
    expect(options[0]!.text()).toContain('테스트ETF 미국배당')
  })

  it('빈칸에서 한글 첫 글자를 조합하는 동안에는 결과 없음 안내를 보여주지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    const input = await render()
    await input.trigger('focus')
    await input.trigger('compositionstart')
    ;(input.element as HTMLInputElement).value = '미'
    await input.trigger('input', { isComposing: true })
    await flushPromises()
    expect(wrapper.text()).not.toContain('검색 결과가 없어요')
  })

  it('한글을 조합하는 동안에는 이전 검색어의 후보를 보여주지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    const input = await render()
    await type('미국')
    expect(wrapper.findAll('[role="option"]')).toHaveLength(5)
    await input.trigger('compositionstart')
    ;(input.element as HTMLInputElement).value = '미국채'
    await input.trigger('input', { isComposing: true })
    await flushPromises()
    expect(wrapper.findAll('[role="option"]')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('검색 결과가 없어요')
  })

  it('빈칸이나 공백만 입력하면 요청하지 않는다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    await render()
    await type('   ')
    expect(get).not.toHaveBeenCalled()
  })

  it('항목에 종목명·종목코드와, 추종 배수에 따라 레버리지·인버스 배지를 보여준다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    await render()
    await type('미국')
    const options = wrapper.findAll('[role="option"]')
    expect(options[0]!.text()).toBe('테스트ETF 미국대표000001')
    expect(options[1]!.text()).toContain('레버리지')
    expect(options[2]!.text()).toContain('인버스')
  })

  it('항목을 누르면 그 ETF 상세 화면으로 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    await render()
    await type('미국')
    await wrapper.findAll('[role="option"]')[1]!.trigger('mousedown')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/etf/000002')
  })

  it('방향키로 항목을 고르고 Enter를 누르면 그 ETF 상세 화면으로 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
    const input = await render()
    await type('미국')
    await input.trigger('keydown', { key: 'ArrowDown' })
    await input.trigger('keydown', { key: 'Enter' })
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/etf/000001')
  })

  it("결과가 5개를 넘을 때만 '검색 결과 전체 보기'가 보인다", async () => {
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(result(FIVE, 5))
      .mockResolvedValueOnce(result(FIVE, 12))
    await render()
    await type('미국')
    expect(wrapper.find('[data-see-all]').exists()).toBe(false)
    await type('테스트')
    expect(wrapper.get('[data-see-all]').text()).toBe("'테스트' 검색 결과 전체 보기")
  })

  it("'검색 결과 전체 보기'를 누르면 Enter처럼 검색어로 ETF 목록 화면 주소를 바꾼다", async () => {
    vi.spyOn(http, 'get').mockResolvedValue(result(FIVE, 12))
    await render()
    await type('미국')
    await wrapper.get('[data-see-all]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe(`/etfs?q=${encodeURIComponent('미국')}`)
  })

  it('종목 결과가 없으면 Enter로 뜻으로 찾아보라고 안내하고, 드롭다운은 자연어 검색을 하지 않는다 (MVP-L10)', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(result([]))
    await render()
    await type('없는종목')
    expect(wrapper.text()).toContain('Enter를 누르면 뜻으로 찾아봐요')
    expect(wrapper.text()).not.toContain('검색 결과가 없어요')
    expect(wrapper.text()).not.toContain('종목명이나 종목코드 6자리로 찾아보세요')
    expect(get.mock.calls.map((call) => call[0])).toEqual(['/api/v1/etfs/search-suggestions'])
  })

  it('조회에 실패하면 드롭다운을 보여주지 않고, 입력이 바뀌면 다시 조회한다', async () => {
    const get = vi
      .spyOn(http, 'get')
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce(result(FIVE))
    await render()
    await type('미국')
    expect(wrapper.find('[role="listbox"]').exists()).toBe(false)
    await type('미국대')
    expect(get).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[role="listbox"]').exists()).toBe(true)
  })

  // 검색창 예시 (MVP-L10 보충: 검색창 예시)
  describe('검색창 예시', () => {
    it('aria-label은 이름이나 조건으로 검색한다고 알리고, placeholder는 첫 자연어 예시다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render()
      expect(input.attributes('aria-label')).toBe('ETF 이름이나 원하는 조건으로 검색')
      expect(input.attributes('placeholder')).toBe(`예: ${NATURAL_LANGUAGE_SEARCH_EXAMPLES[0]}`)
    })

    it('빈 입력에 포커스하면 API를 조회하지 않고 자연어 예시 4개를 보여 준다', async () => {
      const get = vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render()
      await input.trigger('focus')
      await flushPromises()
      expect(wrapper.text()).toContain('이렇게도 찾을 수 있어요')
      expect(wrapper.findAll('[role="option"]').map((o) => o.text())).toEqual([
        ...NATURAL_LANGUAGE_SEARCH_EXAMPLES,
      ])
      expect(get).not.toHaveBeenCalled()
    })

    it('예시를 누르면 그 문장으로 전체 검색을 실행한다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render('/')
      await input.trigger('focus')
      await wrapper.findAll('[role="option"]')[2]!.trigger('mousedown')
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/etfs')
      expect(router.currentRoute.value.query).toEqual({ q: NATURAL_LANGUAGE_SEARCH_EXAMPLES[2] })
    })
  })

  describe('검색 실행', () => {
    it('ETF 목록 화면에서 글자가 있는 채로 Enter를 누르면 주소에 검색어를 붙이고 정렬은 뺀다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render('/etfs?sort=totalFee,asc')
      await type(' 미국 ')
      await input.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/etfs')
      expect(router.currentRoute.value.query).toEqual({ q: '미국' })
    })

    it('메인에서 글자가 있는 채로 Enter를 누르면 검색어를 붙여 ETF 목록 화면으로 간다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render('/')
      await type('미국')
      await input.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/etfs')
      expect(router.currentRoute.value.query).toEqual({ q: '미국' })
    })

    it('빈칸에서 Enter를 누르면 아무 일도 없다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render('/')
      await input.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(router.currentRoute.value.fullPath).toBe('/')
    })

    it('검색 중이면 검색창에 검색어가 채워져 있다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render(`/etfs?q=${encodeURIComponent('미국')}`)
      expect((input.element as HTMLInputElement).value).toBe('미국')
    })

    it('검색 중인 칸에 포커스하면 결과 없음 대신 그 검색어의 후보를 보여준다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const input = await render(`/etfs?q=${encodeURIComponent('미국')}`)
      await input.trigger('focus')
      await flushPromises()
      expect(wrapper.findAll('[role="option"]')).toHaveLength(5)
      expect(wrapper.text()).not.toContain('검색 결과가 없어요')
    })

    it('검색 중에 입력을 비우면 드롭다운이 종목 후보 대신 예시 목록으로 바뀌고 실행된 검색은 그대로다', async () => {
      vi.spyOn(http, 'get').mockResolvedValue(result(FIVE))
      const path = `/etfs?q=${encodeURIComponent('미국')}`
      const input = await render(path)
      await type('미국')
      expect(wrapper.text()).toContain(FIVE[0]!.name)
      await type('')
      await input.trigger('keydown', { key: 'Enter' })
      await flushPromises()
      expect(wrapper.text()).not.toContain(FIVE[0]!.name)
      expect(wrapper.text()).toContain('이렇게도 찾을 수 있어요')
      expect(router.currentRoute.value.fullPath).toBe(path)
    })
  })
})
