import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, RouterView, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import {
  clearGuestResult,
  findProfileTypeContent,
  readGuestResult,
  rememberMemberSubmission,
  saveGuestResult,
  type GuestRiskProfileResult,
  type RiskProfileMemberResult,
} from '@/features/risk-profile'
import { ApiError, http, NetworkError } from '@/shared/api'
import RiskProfileResultPage from './RiskProfileResultPage.vue'

// 한마디·설명이 정해진 유형을 흉내 내려고 콘텐츠 조회만 바꿀 수 있게 둔다. 기본은 실제 콘텐츠다
vi.mock('@/features/risk-profile/profileTypeContent', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/features/risk-profile/profileTypeContent')>()
  return {
    ...actual,
    findProfileTypeContent: vi.fn<typeof actual.findProfileTypeContent>(
      actual.findProfileTypeContent,
    ),
  }
})

const DISCLAIMER =
  '답변을 바탕으로 한 참고 결과예요. 실제 투자는 상품 정보를 직접 확인한 뒤 결정해주세요.'

const GUEST_RESULT: GuestRiskProfileResult = {
  resultId: '00000000-0000-4000-8000-0000000000aa',
  profileType: 'D-T-G',
  investmentPeriod: '3년+',
  interestTopic: '반도체',
  riskLimit: 2,
  questionVersion: 3,
  axes: [
    { axis: 'SWING', side: 'D', reason: '테스트 흔들림 근거' },
    { axis: 'BASKET', side: 'T', reason: '테스트 담는 방식 근거' },
    { axis: 'PAYOUT', side: 'G', reason: '테스트 받는 방식 근거' },
  ],
}
const MEMBER_RESULT: RiskProfileMemberResult = {
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: 'AI·기술',
  riskLimit: 4,
  questionVersion: 3,
  questionVersionChanged: false,
  completedAt: '2026-01-01T09:00:00+09:00',
  version: 1,
  axes: [
    { axis: 'SWING', side: 'S', reason: '테스트 계정 흔들림 근거' },
    { axis: 'BASKET', side: 'M', reason: '테스트 계정 담는 방식 근거' },
    { axis: 'PAYOUT', side: 'I', reason: '테스트 계정 받는 방식 근거' },
  ],
}
const MY_RESULT_PATH = '/api/v1/members/me/risk-profile-result'

const Start = defineComponent({
  render: () => h('p', { 'data-testid': 'test-start' }, '시작 화면'),
})

let wrapper: VueWrapper
let router: Router
let queries: QueryClient

beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  answerCandidates = async () => ({ items: [] })
  // 결과가 보이면 후보를 부른다. 계정 결과를 정하지 않은 테스트에서 계정 결과 조회는 실패로 둔다
  serveMyResult(async () => {
    throw new Error('계정 결과를 정하지 않았다')
  })
})
afterEach(async () => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
  // 비회원 결과는 탭 저장소와 페이지 메모리에 함께 남는다
  clearGuestResult()
  sessionStorage.clear()
  const actual = await vi.importActual<typeof import('@/features/risk-profile/profileTypeContent')>(
    '@/features/risk-profile/profileTypeContent',
  )
  vi.mocked(findProfileTypeContent).mockImplementation(actual.findProfileTypeContent)
})

async function mountAt(path: string, page = RiskProfileResultPage) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/test', component: Start },
      { path: '/test/result', component: page },
      { path: '/:other(.*)*', component: Start },
    ],
  })
  await router.push(path)
  wrapper = mount(defineComponent({ render: () => h(RouterView) }), {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
  })
  await flushPromises()
}

const text = (testId: string) => wrapper.get(`[data-testid="${testId}"]`).text()
const exists = (testId: string) => wrapper.find(`[data-testid="${testId}"]`).exists()

const CANDIDATES_PATH = '/api/v1/etf-recommendations/test-result'
const candidate = (ticker: string) => ({
  ticker,
  name: `후보ETF ${ticker}`,
  totalFee: 0.0005,
  riskLevel: 4,
  assetClass: 'STOCK',
  region: 'DOMESTIC',
  topHoldings: ['구성A'],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
})
/** 결과 페이지 후보 응답. 테스트마다 바꿀 수 있다 */
let answerCandidates: () => Promise<unknown>

/** 계정 결과 조회 응답을 정한다. 부를 때마다 answer를 다시 부른다. 후보 조회는 answerCandidates로 답한다 */
function serveMyResult(answer: () => Promise<unknown>) {
  return vi.spyOn(http, 'get').mockImplementation(async (url) => {
    if (url === MY_RESULT_PATH) return { data: await answer() }
    if (url === CANDIDATES_PATH) return { data: await answerCandidates() }
    throw new Error(`예상하지 못한 조회: ${String(url)}`)
  })
}
/** 계정 결과 조회 횟수. 후보 조회는 세지 않는다 */
const myResultCalls = (spy: ReturnType<typeof serveMyResult>) =>
  spy.mock.calls.filter(([url]) => url === MY_RESULT_PATH).length
/** 후보 조회에 실린 화면 결과 값들 */
const candidateRequests = (spy: ReturnType<typeof serveMyResult>) =>
  spy.mock.calls.filter(([url]) => url === CANDIDATES_PATH).map(([, config]) => config)
const loginAsMember = () => useAuthStore().setAccessToken('test-access')

describe('투자 스타일 테스트 결과 (MVP-T05)', () => {
  it('비회원 결과가 탭에 있으면 유형 이름과 태그 2개(투자 기간·관심 분야)를 보여 준다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(text('result-type-name')).toBe('느긋한 탐험가')
    const tags = wrapper.findAll('[data-testid="result-tag"]').map((t) => t.text())
    expect(tags).toEqual(['#3년_이상_투자', '#반도체_관심'])
  })

  it.each([
    ['1년 안', '상관없음', ['#1년_안에_쓸_돈', '#관심_분야_상관없음']],
    ['1~3년', 'AI·기술', ['#1~3년_투자', '#AI_기술_관심']],
    ['3년+', '2차전지', ['#3년_이상_투자', '#2차전지_관심']],
  ])('태그는 목업처럼 해시태그로 보여 준다 (%s, %s)', async (period, topic, expected) => {
    saveGuestResult({ ...GUEST_RESULT, investmentPeriod: period, interestTopic: topic })
    await mountAt('/test/result')

    const tags = wrapper.findAll('[data-testid="result-tag"]').map((t) => t.text())
    expect(tags).toEqual(expected)
  })

  it('비회원이면 헤더에 로그인 링크가 있고, 로그인 뒤 이 결과 화면으로 돌아온다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    const login = wrapper.get('[data-testid="header-account"]')
    expect(login.text()).toBe('로그인')
    expect(login.attributes('href')).toBe('/login?returnTo=%2Ftest%2Fresult')
  })

  it('로그인한 회원이면 헤더에 내 정보 링크가 있다', async () => {
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    const account = wrapper.get('[data-testid="header-account"]')
    expect(account.text()).toBe('내 정보')
    expect(account.attributes('href')).toBe('/me')
  })

  it('유형 그림과 번호 라벨(콘텐츠 3절 순서)이 나온다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(wrapper.get('[data-testid="result-art"] img').attributes('src')).toContain('d-t-g')
    expect(text('result-art-label')).toBe('08 느긋한 탐험가')
  })

  it('세 기준에서 고른 쪽을 흔들림·담는 방식·받는 방식 순서로 보여 준다', async () => {
    const [swing, basket, payout] = GUEST_RESULT.axes
    saveGuestResult({ ...GUEST_RESULT, axes: [payout!, swing!, basket!] })
    await mountAt('/test/result')

    const picks = wrapper.findAll('[data-testid="result-pick"]').map((p) => p.text())
    expect(picks).toEqual([
      '가격이 출렁여도느긋하게',
      '관심 분야에콕 집어 담고',
      '수익은모아서 크게 받아요',
    ])
  })

  it('응답의 축 순서가 섞여 와도 근거 카드를 흔들림·담는 방식·받는 방식 순서로 보여 준다', async () => {
    const [swing, basket, payout] = GUEST_RESULT.axes
    saveGuestResult({ ...GUEST_RESULT, axes: [payout!, swing!, basket!] })
    await mountAt('/test/result')

    const cards = wrapper.findAll('[data-testid="result-axis-card"]').map((c) => c.text())
    expect(cards).toHaveLength(3)
    expect(cards[0]).toContain('가격이 출렁일 때')
    expect(cards[0]).toContain('테스트 흔들림 근거')
    expect(cards[1]).toContain('담는 방식')
    expect(cards[1]).toContain('테스트 담는 방식 근거')
    expect(cards[2]).toContain('받는 방식')
    expect(cards[2]).toContain('테스트 받는 방식 근거')
  })

  it('근거가 null인 축은 근거 줄을 숨기고 고른 쪽만 보여 준다', async () => {
    const [swing, basket, payout] = GUEST_RESULT.axes
    saveGuestResult({ ...GUEST_RESULT, axes: [swing!, { ...basket!, reason: null }, payout!] })
    await mountAt('/test/result')

    const cards = wrapper.findAll('[data-testid="result-axis-card"]')
    expect(cards[1]!.text()).toContain('콕 집어서')
    expect(cards[1]!.find('[data-testid="result-reason"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="result-reason"]')).toHaveLength(2)
  })

  it('유형의 한마디와 ETF 성격 안내가 든 설명을 콘텐츠 3절 그대로 보여 준다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')
    const content = findProfileTypeContent(GUEST_RESULT.profileType)!

    expect(text('result-tagline')).toBe(content.tagline)
    expect(text('result-description')).toBe(content.description)
  })

  it('한마디·설명이 정해지지 않은 유형은 빈 줄 없이 이름과 태그만 나온다', async () => {
    vi.mocked(findProfileTypeContent).mockReturnValue({
      name: '테스트 유형',
      tagline: null,
      description: null,
      number: '01',
      image: '/test-type.webp',
      tape: 'violet',
    })
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(exists('result-type-name')).toBe(true)
    expect(exists('result-tagline')).toBe(false)
    expect(exists('result-description')).toBe(false)
  })

  it('한마디·설명이 정해진 유형은 이름 아래에 한마디와 설명이 나온다', async () => {
    vi.mocked(findProfileTypeContent).mockReturnValue({
      name: '테스트 유형',
      tagline: '테스트 한마디',
      description: '테스트 설명이에요.',
      number: '01',
      image: '/test-type.webp',
      tape: 'violet',
    })
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(text('result-tagline')).toBe('테스트 한마디')
    expect(text('result-description')).toBe('테스트 설명이에요.')
  })

  it('[다시 하기]를 누르면 시작 화면으로 간다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    await wrapper.get('[data-testid="result-restart"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('고지 문구가 화면 맨 아래에 있다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    const sections = wrapper.findAll('[data-testid="result-page"] > *')
    expect(sections.at(-1)!.attributes('data-testid')).toBe('result-disclaimer')
    expect(text('result-disclaimer')).toBe(DISCLAIMER)
  })

  it('같은 탭에서 결과 페이지를 다시 열면(새로고침) 같은 결과가 나온다', async () => {
    saveGuestResult(GUEST_RESULT)
    expect(JSON.parse(sessionStorage.getItem('riskProfile.guestResult')!)).toEqual(GUEST_RESULT)
    await mountAt('/test/result')
    wrapper.unmount()

    // 새로고침처럼 모듈 메모리를 새로 만들되 탭 저장소는 유지한다.
    vi.resetModules()
    const { default: ReloadedResultPage } = await import('./RiskProfileResultPage.vue')
    await mountAt('/test/result', ReloadedResultPage)

    expect(text('result-type-name')).toBe('느긋한 탐험가')
  })

  it.each(['UNKNOWN', 'toString'])('판정값이 %s여도 저장된 결과를 표시한다', async (side) => {
    sessionStorage.setItem(
      'riskProfile.guestResult',
      JSON.stringify({
        ...GUEST_RESULT,
        axes: GUEST_RESULT.axes.map((axis) => (axis.axis === 'SWING' ? { ...axis, side } : axis)),
      }),
    )
    await mountAt('/test/result')

    expect(text('result-type-name')).toBe('느긋한 탐험가')
    expect(wrapper.findAll('[data-testid="result-pick"]')).toHaveLength(2)
    expect(wrapper.findAll('[data-testid="result-axis-card"]')).toHaveLength(3)
    expect(wrapper.get('[data-testid="result-axis-card"]').text()).toContain(side)
  })

  it('결과가 없는 탭에서 /test/result로 오면 시작 화면으로 간다', async () => {
    await mountAt('/test/result')

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('비회원 결과 화면에 저장 여부 선택창이 없다', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('저장할까요')
  })

  it('화면 문구에 적합성·등급 표현이 없다 (ADR 0019)', async () => {
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    for (const word of ['맞는', '적합', '등급', '투자성향']) {
      expect(wrapper.text()).not.toContain(word)
    }
  })
})

describe('회원 결과 다시 보기 (MVP-T06)', () => {
  it('결과가 있는 회원이 view=account로 오면 계정 결과의 유형·태그·근거 문장이 나온다', async () => {
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    const tags = wrapper.findAll('[data-testid="result-tag"]').map((t) => t.text())
    expect(tags).toHaveLength(2)
    expect(tags[1]).toContain('AI')
    expect(wrapper.findAll('[data-testid="result-reason"]').map((r) => r.text())).toEqual([
      '테스트 계정 흔들림 근거',
      '테스트 계정 담는 방식 근거',
      '테스트 계정 받는 방식 근거',
    ])
  })

  it('탭에 비회원 결과가 없는 회원이 쿼리 없이 와도 계정 결과가 나온다', async () => {
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    expect(exists('result-unsaved')).toBe(false)
  })

  it('방금 제출하지 않은 탭(다른 탭·다시 로그인)에서도 계정 결과 조회로 같은 결과가 나온다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('first-access')
    auth.logout()
    auth.setAccessToken('again-access')
    const get = serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    expect(get).toHaveBeenCalledWith(MY_RESULT_PATH, expect.anything())
    expect(text('result-type-name')).toBe('차곡차곡 수집가')
  })

  it('저장된 문항 버전이 지금과 다르면 유형·설명·태그는 나오고 근거 자리에 다시 하기 안내가 나온다', async () => {
    loginAsMember()
    vi.mocked(findProfileTypeContent).mockReturnValue({
      ...findProfileTypeContent('S-M-I')!,
      tagline: '테스트 한마디',
      description: '테스트 설명',
    })
    serveMyResult(async () => ({
      ...MEMBER_RESULT,
      questionVersion: 2,
      questionVersionChanged: true,
      axes: MEMBER_RESULT.axes.map((axis) => ({ ...axis, reason: null })),
    }))
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    expect(text('result-tagline')).toBe('테스트 한마디')
    expect(text('result-description')).toBe('테스트 설명')
    expect(wrapper.findAll('[data-testid="result-tag"]')).toHaveLength(2)
    expect(text('result-version-changed')).toContain('문항이 바뀌었어요, 다시 해볼래요?')
    expect(exists('result-version-restart')).toBe(true)
    expect(exists('result-reason')).toBe(false)
    // [다시 하기]는 안내 상자 안에만 둔다. 아래 원래 자리 버튼은 숨긴다
    expect(exists('result-restart')).toBe(false)
  })

  it('문항 버전 변경 안내의 [다시 하기]를 누르면 시작 화면으로 간다', async () => {
    loginAsMember()
    serveMyResult(async () => ({ ...MEMBER_RESULT, questionVersionChanged: true }))
    await mountAt('/test/result?view=account')

    await wrapper.get('[data-testid="result-version-restart"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('문항 버전이 같으면 다시 하기 안내가 없고 아래 [다시 하기]가 있다', async () => {
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    expect(exists('result-version-changed')).toBe(false)
    expect(exists('result-restart')).toBe(true)
  })

  it('결과가 없는 회원(RISK_PROFILE_RESULT_NOT_FOUND)은 시작 화면으로 가고 오류 안내가 없다', async () => {
    loginAsMember()
    const logged = vi.spyOn(console, 'error')
    serveMyResult(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(logged).not.toHaveBeenCalled()
  })

  it('MEMBER_NOT_FOUND는 결과 없음으로 보내지 않고 오류 안내를 보인다', async () => {
    loginAsMember()
    serveMyResult(async () => {
      throw new ApiError(404, 'MEMBER_NOT_FOUND', [])
    })
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')
    expect(wrapper.get('[role="alert"]').text()).toContain('회원 정보를 찾을 수 없어요')
    expect(exists('result-page')).toBe(false)
  })

  it('계정 결과를 읽지 못하면(네트워크 오류) 다시 시도 안내가 나오고 결과 화면은 비어 보이지 않는다', async () => {
    loginAsMember()
    let fail = true
    serveMyResult(async () => {
      if (fail) throw new NetworkError('offline')
      return MEMBER_RESULT
    })
    await mountAt('/test/result?view=account')

    expect(wrapper.get('[role="alert"]').text()).toContain('다시 시도')
    expect(exists('result-page')).toBe(false)
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')

    fail = false
    await wrapper
      .findAll('button')
      .find((b) => b.text().includes('다시 시도'))!
      .trigger('click')
    await flushPromises()

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
  })

  it('캐시에 예전 계정 결과가 있어도 다시 읽기에 실패하면 예전 결과를 방금 결과처럼 보여 주지 않는다', async () => {
    loginAsMember()
    // 시작 화면이 읽어 둔 예전 결과가 같은 키(riskProfileKeys.myResult)로 남아 있는 상황
    queries.setQueryData(['risk-profile', 'my-result', useAuthStore().generation], {
      ...MEMBER_RESULT,
      profileType: 'D-T-G',
    })
    serveMyResult(async () => {
      throw new ApiError(500, 'INTERNAL_ERROR', [])
    })
    await mountAt('/test/result?view=account')

    expect(exists('result-page')).toBe(false)
    expect(wrapper.get('[role="alert"]').text()).toContain('다시 시도')
  })

  it('계정 결과를 읽는 동안에는 빈 결과 화면을 보여 주지 않는다', async () => {
    loginAsMember()
    serveMyResult(() => new Promise(() => {}))
    await mountAt('/test/result?view=account')

    expect(exists('result-page')).toBe(false)
    expect(exists('result-loading')).toBe(true)
  })
})

describe('진입별 결과 (MVP-T06 표, MVP-T12 보충 5)', () => {
  it('탭에 비회원 결과 A가 있는 회원이 새로 제출한 뒤 새로고침해도 새 계정 결과가 나오고 A는 남아 있다', async () => {
    saveGuestResult(GUEST_RESULT)
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')
    wrapper.unmount()
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('탭에 비회원 결과가 있는 회원이 view=account로 계정 결과를 연 뒤 새로고침해도 계정 결과이고 탭 결과는 남는다', async () => {
    saveGuestResult(GUEST_RESULT)
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')
    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    wrapper.unmount()
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    expect(exists('result-unsaved')).toBe(false)
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it("회원이 쿼리 없이 오고 탭에 비회원 결과가 있으면 그 결과와 '계정에 저장되지 않은 결과예요'가 나온다", async () => {
    saveGuestResult(GUEST_RESULT)
    loginAsMember()
    const get = serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result')

    expect(text('result-type-name')).toBe(findProfileTypeContent('D-T-G')!.name)
    expect(text('result-unsaved')).toBe('계정에 저장되지 않은 결과예요')
    expect(myResultCalls(get)).toBe(0)
  })

  it('탭의 비회원 결과가 정리된 뒤 로그인 상태가 바뀌면 탭 결과 대신 계정 결과를 다시 고른다', async () => {
    saveGuestResult(GUEST_RESULT)
    loginAsMember()
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result')
    expect(exists('result-unsaved')).toBe(true)

    clearGuestResult()
    useAuthStore().setAccessToken('renewed-access')
    await flushPromises()

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
    expect(exists('result-unsaved')).toBe(false)
  })

  it('비회원은 view=account가 있어도 탭의 결과를 보고, 저장되지 않은 결과 표시는 없다', async () => {
    saveGuestResult(GUEST_RESULT)
    const get = vi.spyOn(http, 'get')
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe(findProfileTypeContent('D-T-G')!.name)
    expect(exists('result-unsaved')).toBe(false)
    expect(myResultCalls(get)).toBe(0)
  })

  it('비회원이 탭에 결과 없이 view=account로 오면 시작 화면으로 간다', async () => {
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('계정 결과를 보는 중에 로그아웃하고 탭에 결과가 없으면 시작 화면으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')
    expect(exists('result-type-name')).toBe(true)

    auth.logout()
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('같은 탭에서 다른 회원으로 로그인하면 이전 회원의 결과를 다시 쓰지 않고 새로 읽는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('first-member-access')
    let current: RiskProfileMemberResult = MEMBER_RESULT
    const get = serveMyResult(async () => current)
    await mountAt('/test/result?view=account')
    expect(text('result-type-name')).toBe('차곡차곡 수집가')

    current = { ...MEMBER_RESULT, profileType: 'D-T-G' }
    auth.setAccessToken('second-member-access')
    await flushPromises()

    expect(myResultCalls(get)).toBe(2)
    expect(text('result-type-name')).toBe(findProfileTypeContent('D-T-G')!.name)
  })
})

describe('다시 보기 중 로그인이 지워지면 (#153)', () => {
  /** 로그인 화면이고, 로그인 뒤 계정 결과 주소로 돌아온다 */
  const isLoginForAccountResult = () =>
    router.currentRoute.value.path === '/login' &&
    router.currentRoute.value.query.returnTo === '/test/result?view=account'

  it('계정 결과를 읽는 중 로그인이 지워지면 로그인 뒤 같은 결과 주소로 돌아오게 로그인 화면으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveMyResult(() => new Promise(() => {}))
    await mountAt('/test/result?view=account')

    auth.clearAfterAuthFailure()
    await flushPromises()

    expect(isLoginForAccountResult()).toBe(true)
  })

  it('계정 결과를 보는 중 로그인이 지워져도 로그인 화면으로 가고, 이전 결과는 남지 않는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result')
    expect(exists('result-type-name')).toBe(true)

    auth.clearAfterAuthFailure()
    await flushPromises()

    expect(isLoginForAccountResult()).toBe(true)
    expect(exists('result-type-name')).toBe(false)
  })

  it('다시 로그인해 돌아오면 계정 결과를 새로 읽어 보여 준다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    let answer = () => new Promise<RiskProfileMemberResult>(() => {})
    const get = serveMyResult(() => answer())
    await mountAt('/test/result?view=account')
    auth.clearAfterAuthFailure()
    await flushPromises()

    answer = async () => MEMBER_RESULT
    auth.setAccessToken('next-access')
    await router.push(String(router.currentRoute.value.query.returnTo))
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')
    expect(get).toHaveBeenCalledTimes(2)
    expect(text('result-type-name')).toBe('차곡차곡 수집가')
  })

  it('제출 직후 결과에서 지워지면 돌아올 곳은 view=account이고, 다른 회원으로 돌아오면 방금 제출 응답 대신 그 회원의 결과를 읽는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('first-member-access')
    rememberMemberSubmission({ ...MEMBER_RESULT, resultId: null }, auth.generation)
    const get = serveMyResult(async () => ({ ...MEMBER_RESULT, profileType: 'D-T-G' }))
    await mountAt('/test/result?view=account&submitted=1')
    expect(text('result-type-name')).toBe('차곡차곡 수집가')

    auth.clearAfterAuthFailure()
    await flushPromises()
    expect(isLoginForAccountResult()).toBe(true)

    auth.setAccessToken('second-member-access')
    await router.push(String(router.currentRoute.value.query.returnTo))
    await flushPromises()

    expect(get).toHaveBeenCalledTimes(1)
    expect(text('result-type-name')).toBe(findProfileTypeContent('D-T-G')!.name)
  })

  it('로그인하지 않고 로그인 화면을 닫아 돌아오면 다시 로그인 화면으로 보내지 않는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveMyResult(() => new Promise(() => {}))
    await mountAt('/test/result?view=account')
    auth.clearAfterAuthFailure()
    await flushPromises()

    await router.push(String(router.currentRoute.value.query.returnTo))
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })
})

describe('유형 기반 후보 (MVP-T05·L06)', () => {
  const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'
  const candidateCards = () => wrapper.findAll('[data-testid="result-candidates"] li')

  it('비회원은 화면 결과의 세 값으로 후보를 받아 근거 다음 자리에 카드로 보여 준다', async () => {
    answerCandidates = async () => ({
      items: [candidate('000001'), candidate('000002'), candidate('000003')],
    })
    const get = serveMyResult(async () => MEMBER_RESULT)
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(candidateRequests(get)).toEqual([
      expect.objectContaining({
        params: { profileType: 'D-T-G', investmentPeriod: '3년+', interestTopic: '반도체' },
      }),
    ])
    expect(candidateCards().map((li) => li.find('a').text())).toEqual([
      '후보ETF 000001',
      '후보ETF 000002',
      '후보ETF 000003',
    ])
    expect(text('result-candidates')).toContain('느긋한 탐험가 스타일 ETF')
    expect(wrapper.text().split(SOURCE)).toHaveLength(2)
    const html = wrapper.html()
    expect(html.indexOf('data-testid="result-reasons"')).toBeLessThan(
      html.indexOf('data-testid="result-candidates"'),
    )
  })

  it('회원이 저장하지 않은 탭 결과를 보면 계정 결과가 아니라 화면의 결과로 후보를 고른다', async () => {
    loginAsMember()
    const get = serveMyResult(async () => MEMBER_RESULT)
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(exists('result-unsaved')).toBe(true)
    expect(candidateRequests(get)).toEqual([
      expect.objectContaining({
        params: { profileType: 'D-T-G', investmentPeriod: '3년+', interestTopic: '반도체' },
      }),
    ])
  })

  it('결과 다시 보기(view=account)에서도 계정 결과 값으로 같은 자리에 후보가 나온다', async () => {
    answerCandidates = async () => ({ items: [candidate('000009')] })
    loginAsMember()
    const get = serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    expect(candidateRequests(get)).toEqual([
      expect.objectContaining({
        params: { profileType: 'S-M-I', investmentPeriod: '1년 안', interestTopic: 'AI·기술' },
      }),
    ])
    expect(candidateCards().map((li) => li.find('a').text())).toEqual(['후보ETF 000009'])
  })

  it('후보 조회는 로그인과 상관없이 토큰을 싣지 않는다', async () => {
    loginAsMember()
    const get = serveMyResult(async () => MEMBER_RESULT)
    await mountAt('/test/result?view=account')

    expect(candidateRequests(get)[0]).toEqual(expect.objectContaining({ authIndependent: true }))
  })

  it('후보가 없으면 후보 영역과 출처가 없다', async () => {
    serveMyResult(async () => MEMBER_RESULT)
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(exists('result-candidates')).toBe(false)
    expect(wrapper.text()).not.toContain(SOURCE)
  })

  it('서버가 결과 값을 받지 않으면(INVALID_INPUT) 오류 대신 후보 영역을 숨긴다', async () => {
    answerCandidates = async () => {
      throw new ApiError(400, 'INVALID_INPUT', [])
    }
    serveMyResult(async () => MEMBER_RESULT)
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(exists('result-candidates')).toBe(false)
  })

  it('후보를 불러오지 못하면 다시 시도할 수 있고, 다시 받으면 카드가 나온다', async () => {
    let fail = true
    answerCandidates = async () => {
      if (fail) throw new NetworkError('timeout')
      return { items: [candidate('000001')] }
    }
    serveMyResult(async () => MEMBER_RESULT)
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    expect(text('result-candidates')).toContain('후보를 불러오지 못했어요')
    fail = false
    await wrapper.get('[data-testid="result-candidates"] button').trigger('click')
    await flushPromises()
    expect(candidateCards()).toHaveLength(1)
  })

  it('카드를 누르면 그 ETF 상세로 가고 ETF 후보 클릭 이벤트가 하나 남는다', async () => {
    answerCandidates = async () => ({ items: [candidate('000001'), candidate('000002')] })
    serveMyResult(async () => MEMBER_RESULT)
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: undefined })
    saveGuestResult(GUEST_RESULT)
    await mountAt('/test/result')

    await candidateCards()[1]!.find('a').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/etf/000002')
    const events = post.mock.calls.filter(([url]) => url === '/api/v1/risk-profiles/events')
    expect(events.map(([, body]) => body)).toEqual([
      { eventType: 'candidate_click', etfTicker: '000002' },
    ])
  })
})
