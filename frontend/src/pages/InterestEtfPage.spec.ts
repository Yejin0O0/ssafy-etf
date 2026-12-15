import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import {
  ApiError,
  DEFAULT_ERROR_MESSAGE,
  http,
  MemberAuthLostError,
  NetworkError,
} from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { useToast } from '@/shared/composables/useToast'
import InterestEtfPage from './InterestEtfPage.vue'

type Item = components['schemas']['InterestEtfListItem']
type List = components['schemas']['InterestEtfListResponse']

function etf(ticker: string, name: string, extra: Partial<Item> = {}): Item {
  return {
    ticker,
    name,
    assetClass: 'STOCK',
    region: 'DOMESTIC',
    yieldMultiple: 1,
    shortTermCash: false,
    riskLevel: 3,
    totalFee: 0.0015,
    netAssets: 123_400_000_000,
    closePrice: 10_235,
    changeRate: 0.0012,
    stale: false,
    delisted: false,
    addedAt: '2026-12-01T09:00:00+09:00',
    missingReasons: {},
    ...extra,
  }
}

const FIRST = etf('000001', '테스트ETF 가')
const SECOND = etf('000002', '테스트ETF 나')
const DELISTED = etf('000003', '테스트ETF 폐지', { delisted: true })

function list(items: Item[], baseDate: string | null = '2026-12-12'): { data: List } {
  return { data: { items, baseDate } }
}

/** 응답 시점을 테스트가 정하는 요청 */
function deferred() {
  let resolve!: () => void
  let reject!: (error: unknown) => void
  const promise = new Promise<{ data: null }>((res, rej) => {
    resolve = () => res({ data: null })
    reject = rej
  })
  return { promise, resolve, reject }
}

let wrapper: VueWrapper
let queries: QueryClient
let router: Router

beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})

afterEach(() => {
  wrapper?.unmount()
  useToast().clear()
  queries.clear()
  vi.restoreAllMocks()
})

async function render() {
  const Blank = { template: '<div />' }
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etf/:ticker', component: Blank },
      { path: '/interest-etfs', component: InterestEtfPage },
    ],
  })
  await router.push('/interest-etfs')
  const App = { template: '<RouterView />' }
  wrapper = mount(App, {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
  })
  await flushPromises()
}

const ROWS = 'ul[aria-label="관심 ETF 목록"] li'

function rowNames() {
  return wrapper.findAll(`${ROWS} a`).map((a) => a.text())
}

function heartOf(name: string) {
  return wrapper.get(`button[aria-label="${name} 관심 ETF 찜"]`)
}

describe('관심 ETF 페이지 (MVP-W03)', () => {
  it('서버가 준 순서대로 행을 그리고, 맨 아래 상장폐지 ETF는 상장폐지로 보인다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, SECOND, DELISTED]))
    await render()

    expect(rowNames()).toEqual(['테스트ETF 가', '테스트ETF 나', '테스트ETF 폐지'])
    expect(wrapper.findAll(ROWS).at(-1)!.text()).toContain('상장폐지')
    expect(wrapper.findAll(ROWS).at(0)!.text()).not.toContain('상장폐지')
  })

  it('상장폐지 행을 누르면 그 ETF의 상세 화면으로 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, DELISTED]))
    await render()

    await wrapper.findAll(`${ROWS} a`).at(-1)!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/etf/000003')
  })

  it('상단에 종가 기준일과 출처를 한 번 보여 주고, 오래된 기준일이어도 경고가 없다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST], '2025-01-02'))
    await render()

    const text = wrapper.text()
    expect(text).toContain('1월 2일 종가 기준')
    expect(text.split('출처: 한국거래소 통계정보, 제로인(ETFro)')).toHaveLength(2)
    expect(text).not.toContain('지연')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('종가 기준일이 없으면 날짜 없이 출처만 보여준다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST], null))
    await render()

    expect(wrapper.text()).not.toContain('종가 기준')
    expect(wrapper.text()).toContain('출처: 한국거래소 통계정보, 제로인(ETFro)')
  })

  it('관심 ETF가 없으면 "아직 관심 ETF가 없어요"만 보이고 버튼·링크가 없다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([]))
    await render()

    expect(wrapper.text()).toContain('아직 관심 ETF가 없어요')
    expect(wrapper.find('main button, main a').exists()).toBe(false)
    expect(wrapper.find(ROWS).exists()).toBe(false)
  })

  it('목록 조회가 실패하면 오류 안내를 보여 주고, 다시 시도하면 다시 조회한다', async () => {
    const get = vi
      .spyOn(http, 'get')
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockResolvedValue(list([FIRST]))
    await render()
    expect(wrapper.find('[role="alert"]').exists()).toBe(true)

    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()

    expect(get).toHaveBeenCalledTimes(2)
    expect(rowNames()).toEqual(['테스트ETF 가'])
  })
})

describe('관심 ETF 삭제 (MVP-W02)', () => {
  it('하트를 누르면 DELETE를 보내고 응답 전에 행이 사라진다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, SECOND]))
    const del = vi.spyOn(http, 'delete').mockReturnValue(deferred().promise)
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()

    expect(del).toHaveBeenCalledWith(
      '/api/v1/members/me/interest-etfs/000001',
      expect.objectContaining({ memberAuthGeneration: useAuthStore().generation }),
    )
    expect(rowNames()).toEqual(['테스트ETF 나'])
  })

  it('삭제에 성공하면 되돌리기 토스트를 띄우지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, SECOND]))
    vi.spyOn(http, 'delete').mockResolvedValue({ data: null })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 나'])
    expect(useToast().toasts.value).toEqual([])
  })

  it('마지막 행을 지우면 "아직 관심 ETF가 없어요"가 보인다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST]))
    vi.spyOn(http, 'delete').mockResolvedValue({ data: null })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('아직 관심 ETF가 없어요')
  })

  it.each([
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['응답 없음(결과 불확실)', new NetworkError('timeout')],
  ])(
    '삭제가 실패하면(%s) 목록을 다시 조회해 서버 목록대로 그리고 다시 시도 안내를 띄운다',
    async (_, error) => {
      const get = vi
        .spyOn(http, 'get')
        .mockResolvedValueOnce(list([FIRST, SECOND]))
        .mockResolvedValue(list([FIRST, SECOND]))
      vi.spyOn(http, 'delete').mockRejectedValue(error)
      await render()

      await heartOf('테스트ETF 가').trigger('click')
      await flushPromises()

      expect(get).toHaveBeenCalledTimes(2)
      expect(rowNames()).toEqual(['테스트ETF 가', '테스트ETF 나'])
      expect(useToast().toasts.value.map((t) => t.message)).toEqual([DEFAULT_ERROR_MESSAGE])
    },
  )

  it('연달아 지우다 하나가 실패하면 진행 중인 삭제가 끝난 뒤 다시 조회한다', async () => {
    const get = vi
      .spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockResolvedValue(list([FIRST]))
    const first = deferred()
    const second = deferred()
    vi.spyOn(http, 'delete').mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await heartOf('테스트ETF 나').trigger('click')
    first.reject(new ApiError(500, 'INTERNAL_ERROR', []))
    await flushPromises()

    // 두 번째 삭제가 끝나기 전에는 다시 조회하지 않아, 지운 행이 다시 나타나지 않는다
    expect(get).toHaveBeenCalledTimes(1)
    expect(rowNames()).toEqual([])

    second.resolve()
    await flushPromises()

    expect(get).toHaveBeenCalledTimes(2)
    expect(rowNames()).toEqual(['테스트ETF 가'])
  })
})

describe('관심 ETF 삭제의 경계 상황 (MVP-W02)', () => {
  it('실패 뒤 다시 조회하는 동안 다른 행을 지우면 그 행은 다시 나타나지 않는다', async () => {
    let answer!: (value: { data: List }) => void
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND, DELISTED]))
      .mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)))
    const third = deferred()
    vi.spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockReturnValueOnce(third.promise)
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()
    await heartOf('테스트ETF 폐지').trigger('click')
    // 다시 조회한 응답은 두 번째 삭제가 서버에 닿기 전 상태다
    answer(list([FIRST, SECOND, DELISTED]))
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 가', '테스트ETF 나'])
  })

  it('보낼 때 로그인이 지워져 요청이 나가지 않았으면 다시 시도 안내와 재조회 없이 로그인 안내를 보여준다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, SECOND]))
    vi.spyOn(http, 'delete').mockImplementation(async () => {
      useAuthStore().logout()
      throw new MemberAuthLostError()
    })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()

    expect(get).toHaveBeenCalledTimes(1)
    expect(useToast().toasts.value).toEqual([])
    expect(wrapper.text()).toContain('로그인이 필요해요')
    expect(wrapper.get('a[href^="/login"]').attributes('href')).toBe(
      '/login?returnTo=%2Finterest-etfs',
    )
  })
})

describe('해제와 겹친 조회 (MVP-W02)', () => {
  function cachedTickers() {
    const cached = queries.getQueriesData<List>({ queryKey: ['interestEtf'] })
    return cached.flatMap(([, data]) => data?.items.map((item) => item.ticker) ?? [])
  }

  it('실패 뒤 다시 조회하는 동안 성공한 해제는 늦게 온 조회 응답이 캐시에 되살리지 않는다', async () => {
    let answer!: (value: { data: List }) => void
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)))
    vi.spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockResolvedValueOnce({ data: null })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()
    await heartOf('테스트ETF 나').trigger('click')
    await flushPromises()
    // 다시 조회한 응답은 '테스트ETF 나' 해제가 서버에 닿기 전 상태다
    answer(list([FIRST, SECOND]))
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 가'])
    // 상세 하트가 보는 캐시에도 해제한 종목이 없다
    expect(cachedTickers()).toEqual(['000001'])
  })

  it('다시 조회가 끝나기 전에 화면을 떠나도, 그사이 성공한 해제는 상세 하트가 보는 캐시에서 빠진다', async () => {
    let answer!: (value: { data: List }) => void
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)))
    vi.spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockResolvedValueOnce({ data: null })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()
    await heartOf('테스트ETF 나').trigger('click')
    await flushPromises()
    // 다시 조회가 끝나기 전에 상세 화면으로 간다
    await router.push('/etf/000001')
    await flushPromises()
    answer(list([FIRST, SECOND]))
    await flushPromises()

    expect(cachedTickers()).not.toContain('000002')
  })

  it('해제가 성공한 뒤 새로 시작한 조회가 그 종목을 담아 오면(다시 찜) 캐시에서 빼지 않는다', async () => {
    let recover!: (value: { data: List }) => void
    const refetched = list([FIRST, SECOND])
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockImplementationOnce(() => new Promise((resolve) => (recover = resolve)))
      .mockResolvedValue(refetched)
    vi.spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockResolvedValueOnce({ data: null })
    await render()

    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()
    await heartOf('테스트ETF 나').trigger('click')
    await flushPromises()
    // '테스트ETF 나' 해제가 끝난 뒤 다른 곳에서 다시 찜했고, 새로 시작한 조회가 다시 조회를 대신한다
    await queries.refetchQueries({ queryKey: ['interestEtf'] })
    recover(list([FIRST, SECOND]))
    await flushPromises()

    expect(cachedTickers()).toContain('000002')
    // 뺄 종목이 없으면 캐시를 고쳐 쓰지 않는다. 받은 응답 객체가 그대로 남아야 상세 하트가 조회 응답으로 알아본다
    const cached = queries
      .getQueriesData<List>({ queryKey: ['interestEtf'] })
      .map(([, data]) => data)
    expect(cached).toContain(refetched.data)
  })

  it('해제한 종목을 다른 곳에서 다시 찜해 다음 조회에 있으면 다시 보인다', async () => {
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockResolvedValue(list([FIRST, SECOND]))
    vi.spyOn(http, 'delete').mockResolvedValue({ data: null })
    await render()
    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()
    expect(rowNames()).toEqual(['테스트ETF 나'])

    // 다른 탭 상세에서 다시 찜한 뒤 이 화면이 다시 조회한다(탭으로 돌아오기 등)
    await queries.refetchQueries()
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 가', '테스트ETF 나'])
  })
})

describe('같은 화면에서 계정을 바꿀 때 (MVP-A03)', () => {
  it('계정 A에서 해제한 종목도 계정 B의 목록에 있으면 보인다', async () => {
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockResolvedValue(list([FIRST]))
    vi.spyOn(http, 'delete').mockResolvedValue({ data: null })
    await render()
    await heartOf('테스트ETF 가').trigger('click')
    await flushPromises()

    useAuthStore().setAccessToken('other-access')
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 가'])
  })

  it('계정 A의 해제 응답이 늦게 와도 계정 B에서 진행 중인 해제를 끝난 것으로 보지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue(list([FIRST, SECOND]))
    const fromA = deferred()
    const fromB = deferred()
    const failing = deferred()
    vi.spyOn(http, 'delete')
      .mockReturnValueOnce(fromA.promise)
      .mockReturnValueOnce(fromB.promise)
      .mockReturnValueOnce(failing.promise)
    await render()
    await heartOf('테스트ETF 가').trigger('click')

    useAuthStore().setAccessToken('other-access')
    await flushPromises()
    await heartOf('테스트ETF 가').trigger('click')
    await heartOf('테스트ETF 나').trigger('click')
    fromA.resolve()
    await flushPromises()
    failing.reject(new ApiError(500, 'INTERNAL_ERROR', []))
    await flushPromises()

    // 계정 B의 '테스트ETF 가' 해제가 아직 진행 중이라, 다시 조회해도 숨긴 채 둔다
    expect(rowNames()).not.toContain('테스트ETF 가')
  })
})

describe('다시 들어올 때 (MVP-W03)', () => {
  it('다시 들어와 조회가 실패하면 캐시의 이전 목록 대신 오류를 보여 주고, 다시 시도하면 새 목록을 그린다', async () => {
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockResolvedValue(list([SECOND]))
    await render()

    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(true)
    expect(rowNames()).toEqual([])

    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 나'])
  })

  it('다시 들어와 받은 목록이 이전 캐시와 같은 밀리초에 와도 새 목록을 그린다', async () => {
    vi.spyOn(Date, 'now').mockReturnValue(1_800_000_000_000)
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockResolvedValue(list([SECOND]))
    await render()

    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 나'])
  })

  it('다시 들어와 조회가 실패하면, 그사이 끝난 이전 화면의 해제가 캐시를 고쳐도 오류를 보여준다', async () => {
    let fail!: (error: unknown) => void
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockImplementationOnce(() => new Promise((_, reject) => (fail = reject)))
    const pending = deferred()
    vi.spyOn(http, 'delete').mockReturnValueOnce(pending.promise)
    await render()

    await heartOf('테스트ETF 나').trigger('click')
    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()
    // 이전 화면의 해제는 다시 들어온 화면의 조회 중에 끝나고, 그 조회는 실패한다
    pending.resolve()
    await flushPromises()
    fail(new ApiError(500, 'INTERNAL_ERROR', []))
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(true)
    expect(rowNames()).toEqual([])
  })

  it('이전에 조회가 실패한 채 다시 들어오면 다시 조회하는 동안 오류가 아니라 불러오는 중으로 보인다', async () => {
    vi.spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST]))
      .mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
      .mockImplementationOnce(() => new Promise(() => {}))
    await render()
    // 화면 밖에서 다시 읽다 실패해 캐시가 오류 상태가 된다
    await queries.refetchQueries()
    await flushPromises()

    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.find('[aria-busy="true"]').exists()).toBe(true)
  })
})

describe('다시 조회 (MVP-W03)', () => {
  it('상세에 갔다가 뒤로가기로 돌아오면 이전 목록을 보여주지 않고 다시 조회한 목록을 그린다', async () => {
    let answer!: (value: { data: List }) => void
    const get = vi
      .spyOn(http, 'get')
      .mockResolvedValueOnce(list([FIRST, SECOND]))
      .mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)))
    await render()

    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()

    // 다시 조회하는 동안 상세에서 지운 ETF가 옛 목록으로 잠깐 보이지 않는다
    expect(get).toHaveBeenCalledTimes(2)
    expect(rowNames()).toEqual([])

    answer(list([SECOND]))
    await flushPromises()

    expect(rowNames()).toEqual(['테스트ETF 나'])
  })
})
