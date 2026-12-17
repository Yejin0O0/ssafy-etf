import { afterEach, beforeEach, describe, expect, it, vi, type MockInstance } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import {
  createMemoryHistory,
  createRouter,
  createWebHistory,
  type Router,
  type RouterHistory,
} from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { clearGuestResult, saveGuestResult } from '@/features/risk-profile'
import { ApiError, http, syncQueriesWithAuth } from '@/shared/api'
import { trackHistoryRestore } from '@/shared/composables/useHistoryRestore'
import EtfListPage from '@/pages/EtfListPage.vue'

/**
 * AI 추천 카드의 추천 갱신 (MVP-L06, 용어집 추천 갱신). 실제 목록 화면에 붙여
 * 목록 재진입·정렬 변경·뒤로가기·로그아웃·검색에서 카드를 언제 다시 조회하는지 본다.
 */
class FakeIntersectionObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
  takeRecords() {
    return []
  }
}

const CARD_PATH = '/api/v1/etf-recommendations'
const item = (name: string) => ({
  ticker: '000001',
  name,
  totalFee: 0.0005,
  riskLevel: 4,
  assetClass: 'STOCK',
  region: 'DOMESTIC',
  topHoldings: [],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
})
const cardWith = (name: string) => ({
  hasRecommendationFactor: true,
  hasRiskProfile: true,
  interestEtfStatus: 'NO_INTEREST_ETF',
  items: [item(name)],
})
const testGuide = {
  hasRecommendationFactor: false,
  hasRiskProfile: false,
  interestEtfStatus: 'NO_INTEREST_ETF',
  items: [],
}
const emptyList = {
  data: {
    items: [],
    baseDate: '2026-12-10',
    page: { number: 0, size: 20, hasNext: false, totalCount: 0 },
  },
}

let wrapper: VueWrapper
let queries: QueryClient
let stopSync: () => void
/** 카드 응답. 테스트 중에 바꿔 '갱신됐는지'를 본다 */
let nextCard: unknown
let get: MockInstance<typeof http.get>

beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const auth = useAuthStore()
  stopSync = syncQueriesWithAuth(queries, {
    generation: () => auth.generation,
    isLoggedIn: () => auth.isLoggedIn,
  })
  vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver)
  nextCard = cardWith('테스트ETF 첫 추천')
  get = vi
    .spyOn(http, 'get')
    .mockImplementation(async (url: string) => (url === CARD_PATH ? { data: nextCard } : emptyList))
})
afterEach(() => {
  wrapper?.unmount()
  stopSync()
  queries.clear()
  clearGuestResult()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

const cardCalls = () => get.mock.calls.filter((call) => call[0] === CARD_PATH)
const cardText = () => wrapper.find('section[aria-label="AI 추천"]').text()
const cardTitle = () => wrapper.find('section[aria-label="AI 추천"] h2').text()

async function render(
  path = '/etfs',
  history: RouterHistory = createMemoryHistory(),
): Promise<Router> {
  const router = createRouter({
    history,
    routes: [
      { path: '/etfs', component: EtfListPage },
      { path: '/etf/:ticker', component: { render: () => null } },
      { path: '/test', component: { render: () => null } },
    ],
  })
  trackHistoryRestore(router)
  await router.push(path)
  wrapper = mount(
    { template: '<RouterView />' },
    { global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] } },
  )
  await flushPromises()
  return router
}

describe('AI 추천 카드 추천 갱신', () => {
  it('비회원이 탭에 결과가 없으면 값을 보내지 않고, 테스트 안내를 보여 준다', async () => {
    nextCard = testGuide
    await render()
    expect(cardCalls()).toHaveLength(1)
    expect(cardCalls()[0]![1]).toMatchObject({ params: {} })
    expect(wrapper.find('[data-test-guide]').exists()).toBe(true)
  })

  it('비회원이 탭에 결과가 있으면 유형 코드·투자 기간·관심 분야를 실어 보낸다', async () => {
    saveGuestResult({
      resultId: 'r',
      profileType: 'S-M-I',
      investmentPeriod: '3년+',
      interestTopic: 'AI·기술',
      riskLimit: 2,
      questionVersion: 1,
      axes: [],
    })
    await render()
    expect(cardCalls()[0]![1]).toMatchObject({
      params: { profileType: 'S-M-I', investmentPeriod: '3년+', interestTopic: 'AI·기술' },
    })
  })

  it('서버가 탭의 결과를 받지 않으면 결과가 없는 것으로 다시 조회해 테스트 안내를 보여 준다', async () => {
    saveGuestResult({
      resultId: 'r',
      profileType: 'X-X-X',
      investmentPeriod: '3년+',
      interestTopic: 'AI·기술',
      riskLimit: 2,
      questionVersion: 1,
      axes: [],
    })
    get.mockImplementation(async (url: string, config?: Parameters<typeof http.get>[1]) => {
      if (url !== CARD_PATH) return emptyList
      if (config?.params && Object.keys(config.params).length > 0)
        throw new ApiError(400, 'INVALID_INPUT', [])
      return { data: testGuide }
    })
    await render()
    expect(cardCalls()).toHaveLength(2)
    expect(cardCalls()[1]![1]).toMatchObject({ params: {} })
    expect(wrapper.find('[data-test-guide]').exists()).toBe(true)
  })

  it('유형 반영 표시를 누르면 회원은 계정 결과, 비회원은 탭의 결과로 간다', async () => {
    await render()
    expect(wrapper.find('a[data-reflection]').attributes('href')).toBe('/test/result')
    wrapper.unmount()
    queries.clear()
    useAuthStore().setAccessToken('member-access')
    await render()
    expect(wrapper.find('a[data-reflection]').attributes('href')).toBe('/test/result?view=account')
  })

  it('정렬만 바꾸면 카드를 다시 조회하지 않는다', async () => {
    const router = await render()
    nextCard = cardWith('테스트ETF 바뀐 추천')
    await router.replace('/etfs?sort=totalFee,asc')
    await flushPromises()
    expect(cardCalls()).toHaveLength(1)
    expect(cardText()).toContain('테스트ETF 첫 추천')
  })

  it('상세에서 찜한 뒤 뒤로가기로 돌아오면 카드는 이전 스냅샷 그대로다', async () => {
    const router = await render()
    await router.push('/etf/000001')
    await flushPromises()
    nextCard = cardWith('테스트ETF 찜 반영 추천')
    router.back()
    await flushPromises()
    await flushPromises()
    expect(cardCalls()).toHaveLength(1)
    expect(cardText()).toContain('테스트ETF 첫 추천')
  })

  it('검색한 뒤 뒤로가기로 검색 전 목록에 돌아오면 그 기록의 카드를 다시 조회하지 않고 보여 준다', async () => {
    const router = await render()
    await router.push('/etfs?q=AI')
    await flushPromises()
    nextCard = cardWith('테스트ETF 바뀐 추천')
    router.back()
    await flushPromises()
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(cardTitle()).toBe('AI 추천')
    expect(cardText()).toContain('테스트ETF 첫 추천')
  })

  it('검색 결과에서 상세에 다녀온 뒤 뒤로가기로 검색 전 목록에 돌아와도 그 기록의 카드를 보여 준다', async () => {
    const router = await render()
    await router.push('/etfs?q=AI')
    await flushPromises()
    await router.push('/etf/000001')
    await flushPromises()
    router.back()
    await flushPromises()
    await flushPromises()
    nextCard = cardWith('테스트ETF 바뀐 추천')
    router.back()
    await flushPromises()
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(cardText()).toContain('테스트ETF 첫 추천')
  })

  it('검색한 뒤 검색을 풀면 새 기록이므로 카드를 다시 조회한다', async () => {
    const router = await render()
    await router.push('/etfs?q=AI')
    await flushPromises()
    nextCard = cardWith('테스트ETF 바뀐 추천')
    await router.push('/etfs')
    await flushPromises()
    expect(cardCalls()).toHaveLength(3)
    expect(cardCalls()[2]![1]).toMatchObject({ params: {} })
    expect(cardText()).toContain('테스트ETF 바뀐 추천')
  })

  it('비회원으로 받은 카드는 목록을 떠난 사이 같은 세대로 로그인이 복원되면 뒤로가기로 돌아와도 다시 조회한다', async () => {
    const auth = useAuthStore()
    const router = await render()
    await router.push('/etf/000001')
    await flushPromises()
    // 다른 탭 알림 뒤 같은 회원으로 재발급되면 세대는 그대로 두고 토큰만 채운다
    const generation = auth.generation
    auth.accessToken = 'member-access'
    expect(auth.generation).toBe(generation)
    nextCard = cardWith('테스트ETF 회원 추천')
    router.back()
    await flushPromises()
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(cardText()).toContain('테스트ETF 회원 추천')
  })

  it('검색 중에 같은 세대로 로그인이 복원되면 검색 전 기록으로 돌아와도 비회원 카드를 쓰지 않고 다시 조회한다', async () => {
    const auth = useAuthStore()
    const router = await render()
    await router.push('/etfs?q=AI')
    await flushPromises()
    auth.accessToken = 'member-access'
    await flushPromises()
    nextCard = cardWith('테스트ETF 회원 추천')
    router.back()
    await flushPromises()
    await flushPromises()
    // 검색 전 카드, 검색 중 카드, 로그인 복원 뒤 검색 중 카드, 돌아온 검색 전 카드
    expect(cardCalls()).toHaveLength(4)
    expect(cardText()).toContain('테스트ETF 회원 추천')
  })

  it('목록을 보는 중 같은 세대로 로그인이 복원되면 회원 응답이 올 때까지 비회원 카드를 보여 주지 않는다', async () => {
    const auth = useAuthStore()
    await render()
    expect(cardText()).toContain('테스트ETF 첫 추천')
    let answer: (value: unknown) => void = () => {}
    get.mockImplementation((url: string) =>
      url === CARD_PATH ? new Promise((resolve) => (answer = resolve)) : Promise.resolve(emptyList),
    )
    auth.accessToken = 'member-access'
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(wrapper.text()).not.toContain('테스트ETF 첫 추천')
    answer({ data: cardWith('테스트ETF 회원 추천') })
    await flushPromises()
    expect(cardText()).toContain('테스트ETF 회원 추천')
  })

  it('찜하거나 테스트를 다시 한 뒤 목록에 새로 들어오면 카드를 다시 조회해 갱신한다', async () => {
    const router = await render()
    await router.push('/test')
    await flushPromises()
    nextCard = cardWith('테스트ETF 새 추천')
    await router.push('/etfs')
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(cardText()).toContain('테스트ETF 새 추천')
  })

  it('로그아웃하면 비회원 기준으로 다시 조회하고, 탭에 결과가 없으면 테스트 안내를 보여 준다', async () => {
    useAuthStore().setAccessToken('member-access')
    await render()
    expect(cardText()).toContain('테스트ETF 첫 추천')
    nextCard = testGuide
    useAuthStore().logout()
    await flushPromises()
    expect(cardCalls()).toHaveLength(2)
    expect(cardCalls()[1]![1]).toMatchObject({ params: {} })
    expect(wrapper.find('[data-test-guide]').exists()).toBe(true)
  })

  describe('검색 중 (MVP-L06·S02)', () => {
    const guestResult = {
      resultId: 'r',
      profileType: 'S-M-I',
      investmentPeriod: '3년+',
      interestTopic: 'AI·기술',
      riskLimit: 2,
      questionVersion: 1,
      axes: [],
    }

    it('검색 중이면 검색어를 실어 카드를 조회하고 제목에 검색어를 넣어 보여 준다', async () => {
      await render('/etfs?q=AI')
      expect(cardCalls()).toHaveLength(1)
      expect(cardCalls()[0]![1]).toMatchObject({ params: { q: 'AI' } })
      expect(cardTitle()).toBe("'AI' 중 나에게 맞는 ETF")
      expect(cardText()).toContain('테스트ETF 첫 추천')
    })

    it('비회원은 탭의 테스트 결과와 검색어를 함께 실어 보낸다', async () => {
      saveGuestResult(guestResult)
      await render('/etfs?q=AI')
      expect(cardCalls()[0]![1]).toMatchObject({
        params: {
          profileType: 'S-M-I',
          investmentPeriod: '3년+',
          interestTopic: 'AI·기술',
          q: 'AI',
        },
      })
    })

    it('서버가 탭의 결과를 받지 않아 다시 조회할 때도 검색어는 남긴다', async () => {
      saveGuestResult({ ...guestResult, profileType: 'X-X-X' })
      get.mockImplementation(async (url: string, config?: Parameters<typeof http.get>[1]) => {
        if (url !== CARD_PATH) return emptyList
        if ((config?.params as Record<string, unknown>)?.profileType)
          throw new ApiError(400, 'INVALID_INPUT', [])
        return { data: testGuide }
      })
      await render('/etfs?q=AI')
      expect(cardCalls()).toHaveLength(2)
      expect(cardCalls()[1]![1]).toMatchObject({ params: { q: 'AI' } })
      expect(wrapper.find('[data-search-test-guide]').exists()).toBe(true)
    })

    it('추천 요소가 없으면 검색어가 들어간 한 줄 문구를 보여 주고, 검색을 풀면 평소 테스트 안내로 돌아온다', async () => {
      nextCard = testGuide
      const router = await render('/etfs?q=AI')
      expect(wrapper.find('[data-search-test-guide]').text()).toContain("'AI' 중 나에게 맞는 ETF")
      expect(wrapper.find('[data-test-guide]').exists()).toBe(false)
      await router.push('/etfs')
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(wrapper.find('[data-search-test-guide]').exists()).toBe(false)
      expect(wrapper.find('[data-test-guide]').exists()).toBe(true)
    })

    it('검색을 풀면 검색어 없이 다시 조회해 평소 카드로 돌아온다', async () => {
      const router = await render('/etfs?q=AI')
      nextCard = cardWith('테스트ETF 평소 추천')
      await router.push('/etfs')
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(cardCalls()[1]![1]).toMatchObject({ params: {} })
      expect(cardTitle()).toBe('AI 추천')
      expect(cardText()).toContain('테스트ETF 평소 추천')
    })

    it('검색어를 바꾸면 새 검색어로 다시 조회하고, 뒤로가기로 이전 검색에 돌아오면 그 기록의 카드를 다시 조회하지 않는다', async () => {
      const router = await render('/etfs?q=AI')
      nextCard = cardWith('테스트ETF 반도체 추천')
      await router.push('/etfs?q=반도체')
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(cardCalls()[1]![1]).toMatchObject({ params: { q: '반도체' } })
      expect(cardText()).toContain('테스트ETF 반도체 추천')
      nextCard = cardWith('테스트ETF 바뀐 추천')
      router.back()
      await flushPromises()
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(cardTitle()).toBe("'AI' 중 나에게 맞는 ETF")
      expect(cardText()).toContain('테스트ETF 첫 추천')
    })

    it('검색 중 상세에 다녀와 뒤로가기로 돌아오면 검색 중 카드를 다시 조회하지 않는다', async () => {
      const router = await render('/etfs?q=AI')
      await router.push('/etf/000001')
      await flushPromises()
      nextCard = cardWith('테스트ETF 바뀐 추천')
      router.back()
      await flushPromises()
      await flushPromises()
      expect(cardCalls()).toHaveLength(1)
      expect(cardText()).toContain('테스트ETF 첫 추천')
    })

    it('같은 검색어로 다시 검색하면 새 기록이므로 카드를 다시 조회한다', async () => {
      const router = await render('/etfs?q=AI')
      await router.push('/etfs')
      await flushPromises()
      nextCard = cardWith('테스트ETF 다시 검색 추천')
      await router.push('/etfs?q=AI')
      await flushPromises()
      expect(cardCalls()).toHaveLength(3)
      expect(cardText()).toContain('테스트ETF 다시 검색 추천')
    })

    it('AI → 반도체 → AI로 검색한 뒤 두 번 뒤로가면 첫 AI 기록의 카드를 다시 조회하지 않고 보여 준다', async () => {
      const router = await render('/etfs?q=AI')
      nextCard = cardWith('테스트ETF 반도체 추천')
      await router.push('/etfs?q=반도체')
      await flushPromises()
      nextCard = cardWith('테스트ETF 두 번째 AI 추천')
      await router.push('/etfs?q=AI')
      await flushPromises()
      expect(cardCalls()).toHaveLength(3)
      nextCard = cardWith('테스트ETF 바뀐 추천')
      router.back()
      await flushPromises()
      await flushPromises()
      router.back()
      await flushPromises()
      await flushPromises()
      expect(cardCalls()).toHaveLength(3)
      expect(cardText()).toContain('테스트ETF 첫 추천')
      router.forward()
      await flushPromises()
      await flushPromises()
      router.forward()
      await flushPromises()
      await flushPromises()
      expect(cardCalls()).toHaveLength(3)
      expect(cardText()).toContain('테스트ETF 두 번째 AI 추천')
    })

    it('정렬을 바꾼 검색 중에 같은 검색어로 다시 검색하면 새 기록이므로 카드를 다시 조회하고, 뒤로가면 이전 카드를 보여 준다', async () => {
      const router = await render('/etfs?q=AI')
      await router.replace('/etfs?q=AI&sort=totalFee,asc')
      await flushPromises()
      nextCard = cardWith('테스트ETF 다시 검색 추천')
      // 검색창은 새 검색에서 정렬을 빼고 기록을 쌓는다
      await router.push('/etfs?q=AI')
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(cardText()).toContain('테스트ETF 다시 검색 추천')
      router.back()
      await flushPromises()
      await flushPromises()
      expect(cardCalls()).toHaveLength(2)
      expect(cardText()).toContain('테스트ETF 첫 추천')
    })

    it('본문 바로가기(네이티브 해시 이동) 뒤에 정렬만 바꿔도 카드를 다시 조회하지 않는다', async () => {
      const previousUrl = window.location.href
      const previousState = window.history.state
      window.history.replaceState(null, '', '/etfs?q=AI')
      const history = createWebHistory()
      try {
        const router = await render('/etfs?q=AI', history)
        window.location.hash = 'main'
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs?q=AI#main'))
        await flushPromises()
        nextCard = cardWith('테스트ETF 바뀐 추천')
        await router.replace('/etfs?q=AI&sort=totalFee,asc')
        await flushPromises()
        expect(cardCalls()).toHaveLength(1)
        expect(cardText()).toContain('테스트ETF 첫 추천')
      } finally {
        history.destroy()
        window.history.replaceState(previousState, '', previousUrl)
      }
    })

    it('본문 바로가기 뒤 정렬을 바꾸고 상세에 다녀와도 뒤로가기로 그 카드를 다시 조회하지 않고 보여 준다', async () => {
      const previousUrl = window.location.href
      const previousState = window.history.state
      window.history.replaceState(null, '', '/etfs?q=AI')
      const history = createWebHistory()
      try {
        const router = await render('/etfs?q=AI', history)
        window.location.hash = 'main'
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs?q=AI#main'))
        await flushPromises()
        await router.replace('/etfs?q=AI&sort=totalFee,asc')
        await flushPromises()
        await router.push('/etf/000001')
        await flushPromises()
        nextCard = cardWith('테스트ETF 바뀐 추천')
        router.back()
        await vi.waitFor(() =>
          expect(router.currentRoute.value.fullPath).toBe('/etfs?q=AI&sort=totalFee,asc'),
        )
        await flushPromises()
        await flushPromises()
        expect(cardCalls()).toHaveLength(1)
        expect(cardText()).toContain('테스트ETF 첫 추천')
      } finally {
        history.destroy()
        window.history.replaceState(previousState, '', previousUrl)
      }
    })

    it('본문 바로가기 뒤 같은 검색어로 다시 검색하면 새 기록이므로 카드를 다시 조회한다', async () => {
      const previousUrl = window.location.href
      const previousState = window.history.state
      window.history.replaceState(null, '', '/etfs?q=AI')
      const history = createWebHistory()
      try {
        const router = await render('/etfs?q=AI', history)
        window.location.hash = 'main'
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs?q=AI#main'))
        await flushPromises()
        nextCard = cardWith('테스트ETF 바뀐 추천')
        // 검색창 제출은 해시 없는 주소로 새 기록을 쌓는다
        await router.push('/etfs?q=AI')
        await flushPromises()
        expect(cardCalls()).toHaveLength(2)
        expect(cardText()).toContain('테스트ETF 바뀐 추천')
      } finally {
        history.destroy()
        window.history.replaceState(previousState, '', previousUrl)
      }
    })

    it('카드를 다시 받는 중에 본문 바로가기로 이동해도 그 응답을 기다려 보여 준다', async () => {
      const previousUrl = window.location.href
      const previousState = window.history.state
      window.history.replaceState(null, '', '/etfs?q=AI')
      const history = createWebHistory()
      try {
        const auth = useAuthStore()
        const router = await render('/etfs?q=AI', history)
        let answer: (value: unknown) => void = () => {}
        get.mockImplementation((url: string) =>
          url === CARD_PATH
            ? new Promise((resolve) => (answer = resolve))
            : Promise.resolve(emptyList),
        )
        // 같은 세대로 로그인이 복원되면 회원 카드를 다시 받는다
        auth.accessToken = 'member-access'
        await flushPromises()
        expect(cardCalls()).toHaveLength(2)
        window.location.hash = 'main'
        await vi.waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/etfs?q=AI#main'))
        await flushPromises()
        answer({ data: cardWith('테스트ETF 회원 추천') })
        await flushPromises()
        expect(cardCalls()).toHaveLength(2)
        expect(cardText()).toContain('테스트ETF 회원 추천')
      } finally {
        history.destroy()
        window.history.replaceState(previousState, '', previousUrl)
      }
    })

    it('정렬만 바꾸면 검색 중 카드를 다시 조회하지 않는다', async () => {
      const router = await render('/etfs?q=AI')
      await router.replace('/etfs?q=AI&sort=totalFee,asc')
      await flushPromises()
      expect(cardCalls()).toHaveLength(1)
    })
  })

  describe('자연어 검색 (MVP-L10)', () => {
    const q = '배당 많이 주는 반도체'
    let serverKey = 'key-1'
    beforeEach(() => {
      serverKey = 'key-1'
      // 목록은 자연어 검색 응답을 주고, 카드는 키를 보냈는데 해석이 바뀌었으면 409다
      get.mockImplementation(async (url: string, config) => {
        const params = (config?.params ?? {}) as { drop?: string; interpretationKey?: string }
        if (params.interpretationKey && params.interpretationKey !== serverKey) {
          throw new ApiError(409, 'ETF_SEARCH_INTERPRETATION_CHANGED', [])
        }
        if (url === CARD_PATH) return { data: nextCard }
        const dropped = params.drop?.split(',') ?? []
        return {
          data: {
            ...emptyList.data,
            searchInterpretation: {
              searchIntent: 'ETF_SEARCH',
              conditions: [
                { key: 'theme', value: '반도체' },
                { key: 'distributionRate', value: null },
              ].filter((c) => !dropped.includes(c.key)),
              hasRemainingMeaning: false,
              interpretationKey: serverKey,
            },
          },
        }
      })
    })
    const dropButton = (label: string) => wrapper.get(`button[aria-label="${label} 조건 빼기"]`)
    const changedNotice = () => wrapper.find('[role="status"][aria-label="검색 결과 바뀜 안내"]')

    it('새 검색은 키 없이, 칩 ✕는 뺀 조건과 이전 목록 응답의 키를 실어 카드를 다시 조회한다', async () => {
      const router = await render(`/etfs?q=${encodeURIComponent(q)}`)
      expect(cardCalls()).toHaveLength(1)
      expect(cardCalls()[0]![1]).toMatchObject({ params: { q } })
      expect(cardCalls()[0]![1]!.params).not.toHaveProperty('interpretationKey')
      nextCard = cardWith('테스트ETF 조건 뺀 추천')
      await dropButton('반도체').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q, drop: 'theme' })
      expect(cardCalls()).toHaveLength(2)
      expect(cardCalls()[1]![1]).toMatchObject({
        params: { q, drop: 'theme', interpretationKey: 'key-1' },
      })
      expect(cardText()).toContain('테스트ETF 조건 뺀 추천')
    })

    it('주소의 drop으로 들어오면(새로고침) 그 조건을 빼고 키 없이 카드를 조회한다', async () => {
      await render(`/etfs?q=${encodeURIComponent(q)}&drop=theme`)
      expect(cardCalls()[0]![1]!.params).toEqual({ q, drop: 'theme' })
    })

    it("칩 ✕ 카드 요청이 해석 바뀜(409)이면 '검색 결과가 바뀌었어요'를 띄우고, 카드의 다시 시도는 drop 없이 다시 검색한다", async () => {
      // 카드 요청 사이에만 해석이 바뀐 경우를 보려고 목록 응답 키는 그대로 두고 카드만 409로 만든다
      const router = await render(`/etfs?q=${encodeURIComponent(q)}`)
      get.mockImplementation(async (url: string, config) => {
        const params = (config?.params ?? {}) as { interpretationKey?: string }
        if (url === CARD_PATH && params.interpretationKey) {
          throw new ApiError(409, 'ETF_SEARCH_INTERPRETATION_CHANGED', [])
        }
        return url === CARD_PATH ? { data: nextCard } : emptyList
      })
      await dropButton('반도체').trigger('click')
      await flushPromises()
      expect(changedNotice().text()).toContain('검색 결과가 바뀌었어요')
      await wrapper.get('section[aria-label="AI 추천"] button').trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.query).toEqual({ q })
      expect(cardCalls().at(-1)![1]!.params).toEqual({ q })
    })
  })
})
