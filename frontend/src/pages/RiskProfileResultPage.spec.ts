import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter, RouterView, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import {
  clearGuestResult,
  clearMemberResult,
  findProfileTypeContent,
  rememberMemberResult,
  saveGuestResult,
  type GuestRiskProfileResult,
  type RiskProfileResult,
} from '@/features/risk-profile'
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
const MEMBER_RESULT: RiskProfileResult = {
  ...GUEST_RESULT,
  resultId: null,
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: 'AI·기술',
}

const Start = defineComponent({
  render: () => h('p', { 'data-testid': 'test-start' }, '시작 화면'),
})

let wrapper: VueWrapper
let router: Router

beforeEach(() => {
  setActivePinia(createPinia())
})
afterEach(async () => {
  wrapper?.unmount()
  // 비회원 결과는 탭 저장소와 페이지 메모리에 함께 남는다
  clearGuestResult()
  sessionStorage.clear()
  clearMemberResult()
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
    global: { plugins: [router] },
  })
  await flushPromises()
}

const text = (testId: string) => wrapper.get(`[data-testid="${testId}"]`).text()
const exists = (testId: string) => wrapper.find(`[data-testid="${testId}"]`).exists()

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
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    rememberMemberResult(MEMBER_RESULT, auth.generation)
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

describe('회원 결과 (view=account)', () => {
  it('로그인한 회원이 방금 받은 결과를 view=account에서 보여 준다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    rememberMemberResult(MEMBER_RESULT, auth.generation)
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
  })

  it('탭에 비회원 결과가 있어도 view=account면 방금 받은 회원 결과를 보여 준다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    saveGuestResult(GUEST_RESULT)
    rememberMemberResult(MEMBER_RESULT, auth.generation)
    await mountAt('/test/result?view=account')

    expect(text('result-type-name')).toBe('차곡차곡 수집가')
  })

  it('방금 받은 회원 결과가 없으면(새로고침 등) view=account도 시작 화면으로 간다', async () => {
    useAuthStore().setAccessToken('test-access')
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('로그아웃한 뒤에는 남아 있던 회원 결과를 보여 주지 않고 시작 화면으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    rememberMemberResult(MEMBER_RESULT, auth.generation)
    auth.logout()
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('같은 탭에서 다른 회원으로 로그인하면 이전 회원의 결과를 보여 주지 않고 시작 화면으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('first-member-access')
    rememberMemberResult(MEMBER_RESULT, auth.generation)
    auth.setAccessToken('second-member-access')
    await mountAt('/test/result?view=account')

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('결과를 보는 중에 로그인 상태가 끝나면 결과를 걷고 시작 화면으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    rememberMemberResult(MEMBER_RESULT, auth.generation)
    await mountAt('/test/result?view=account')
    expect(exists('result-type-name')).toBe(true)

    auth.clearAfterAuthFailure()
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })
})
