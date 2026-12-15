import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import {
  createMemoryHistory,
  createRouter,
  RouterView,
  type HistoryState,
  type Router,
} from 'vue-router'
import {
  findProfileTypeContent,
  recordRiskProfileEvent,
  SHARE_PREVIEW_STATE,
  type RiskProfileEventRequest,
} from '@/features/risk-profile'
import RiskProfileSharedPage from './RiskProfileSharedPage.vue'

vi.mock('@/features/risk-profile/api/riskProfileEvents', () => ({
  recordRiskProfileEvent: vi.fn<(body: RiskProfileEventRequest) => Promise<void>>(() =>
    Promise.resolve(),
  ),
}))
const recorded = () => vi.mocked(recordRiskProfileEvent).mock.calls.map((c) => c[0])

// 공유 화면 (MVP-T09). 보낸 사람의 유형과 태그만 링크로 정해진다
const Start = defineComponent({
  render: () => h('p', { 'data-testid': 'test-start' }, '시작 화면'),
})

let wrapper: VueWrapper
let router: Router

afterEach(() => {
  wrapper?.unmount()
  vi.mocked(recordRiskProfileEvent).mockClear()
})

async function openAt(path: string, state?: HistoryState) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/test', component: Start },
      { path: '/test/shared/:code', component: RiskProfileSharedPage },
    ],
  })
  const target = router.resolve(path)
  await router.push({ path: target.path, query: target.query, state })
  wrapper = mount(defineComponent({ render: () => h(RouterView) }), {
    global: { plugins: [router] },
  })
  await flushPromises()
}

const text = (testId: string) => wrapper.get(`[data-testid="${testId}"]`).text()
const tags = () => wrapper.findAll('[data-testid="shared-tag"]').map((t) => t.text())

describe('공유 화면 (MVP-T09)', () => {
  // 공유 결과 화면은 전역 헤더(MVP-H03)를 쓴다
  it('전역 헤더 하나만 그리고, 문항 화면의 자체 헤더(홈으로)는 없다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(wrapper.findAll('header')).toHaveLength(1)
    expect(wrapper.find('nav[aria-label="주 메뉴"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('← 홈으로')
  })

  it("말풍선 '나는 이런 투자자래!'와 유형 이름·태그 2개가 나온다", async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(text('shared-bubble')).toBe('나는 이런 투자자래!')
    expect(text('shared-type-name')).toBe('차곡차곡 수집가')
    expect(tags()).toEqual(['#1년_안에_쓸_돈', '#AI_기술_관심'])
  })

  it('보낸 사람의 근거·후보·답변은 보여 주지 않는다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(wrapper.find('[data-testid="result-reasons"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="result-axis-card"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="result-share"]').exists()).toBe(false)
  })

  it('결과 페이지와 같은 한마디·설명(ETF 성격 안내)이 나오고, ETF 상품 카드나 상세 링크는 없다', async () => {
    await openAt('/test/shared/D-T-G?period=gt3y&topic=semiconductor&ref=copy')
    const content = findProfileTypeContent('D-T-G')!

    expect(text('shared-tagline')).toBe(content.tagline)
    expect(text('shared-description')).toBe(content.description)
    expect(wrapper.findAll('a[href^="/etf/"]')).toHaveLength(0)
    expect(wrapper.text()).not.toMatch(/\d{6}/)
  })

  it('period가 모르는 값이면 투자 기간 태그만 빠지고 나머지는 그대로다', async () => {
    await openAt('/test/shared/D-T-G?period=10y&topic=battery')

    expect(text('shared-type-name')).toBe('느긋한 탐험가')
    expect(tags()).toEqual(['#2차전지_관심'])
  })

  it('period·topic이 없으면 태그 없이 유형 이름만 나온다', async () => {
    await openAt('/test/shared/D-T-G')

    expect(text('shared-type-name')).toBe('느긋한 탐험가')
    expect(tags()).toEqual([])
  })

  it('유형 코드가 잘못되면 시작 화면으로 간다', async () => {
    await openAt('/test/shared/X-Y-Z?period=lt1y')

    expect(router.currentRoute.value.fullPath).toBe('/test')
    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)
  })

  it('같은 링크를 다시 열면 같은 유형과 태그가 나온다', async () => {
    const link = '/test/shared/S-T-G?period=gt3y&topic=any&ref=copy'
    await openAt(link)
    const first = [text('shared-type-name'), ...tags()]
    wrapper.unmount()

    await openAt(link)

    expect([text('shared-type-name'), ...tags()]).toEqual(first)
  })

  it('[나도 하러 가기]는 진입 경로 share와 ref를 붙여 시작 화면으로 간다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=copy')

    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share&ref=copy')
  })

  it('ref가 없거나 모르는 값이면 [나도 하러 가기]는 ref 없이 entry=share만 붙인다', async () => {
    await openAt('/test/shared/S-M-I?ref=kakao')

    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share')
  })
})

describe('공유 화면 조회 기록 (MVP-T11)', () => {
  it('공유 화면이 뜨면 링크의 ref를 유입 채널로 공유 화면 조회를 한 번 남긴다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(recorded()).toEqual([{ eventType: 'share_view', channel: 'share' }])
  })

  it('ref가 없거나 모르는 값이면 유입 채널 없이 남긴다', async () => {
    await openAt('/test/shared/S-M-I?ref=kakao')

    expect(recorded()).toEqual([{ eventType: 'share_view' }])
  })

  it('유형 코드가 잘못되어 시작 화면으로 보내면 남기지 않는다', async () => {
    await openAt('/test/shared/X-Y-Z?ref=share')

    expect(router.currentRoute.value.path).toBe('/test')
    expect(recorded()).toEqual([])
  })

  it('보내는 사람이 미리보기로 열면 남기지 않는다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai', SHARE_PREVIEW_STATE)

    expect(text('shared-type-name')).not.toBe('')
    expect(recorded()).toEqual([])
  })

  it('주소에 preview가 있어도 화면 이동 상태가 아니면 받는 사람의 조회로 센다', async () => {
    await openAt('/test/shared/S-M-I?ref=copy&preview=1')

    expect(recorded()).toEqual([{ eventType: 'share_view', channel: 'copy' }])
  })

  it('미리보기에서 [나도 하러 가기]를 누르면 공유에서 온 시작으로 넘기지 않는다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai', SHARE_PREVIEW_STATE)

    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test')
  })

  it('미리보기에서 받는 사람의 공유 화면으로 옮기면 [나도 하러 가기]도 공유에서 온 시작이 된다', async () => {
    await openAt('/test/shared/S-M-I', SHARE_PREVIEW_STATE)

    await router.push('/test/shared/D-T-G?ref=copy')
    await flushPromises()
    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(recorded()).toEqual([{ eventType: 'share_view', channel: 'copy' }])
    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share&ref=copy')
  })

  it('공유 화면에서 다른 공유 화면으로 옮기면 그 화면의 조회도 남긴다', async () => {
    await openAt('/test/shared/S-M-I?ref=share')

    await router.push('/test/shared/D-T-G?ref=copy')
    await flushPromises()

    expect(recorded()).toEqual([
      { eventType: 'share_view', channel: 'share' },
      { eventType: 'share_view', channel: 'copy' },
    ])
  })
})
