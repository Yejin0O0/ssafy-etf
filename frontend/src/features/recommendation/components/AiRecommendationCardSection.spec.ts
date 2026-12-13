import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import BaseRiskGauge from '@/shared/components/BaseRiskGauge.vue'
import { aiRecommendationCardView } from '../aiRecommendationCardView'
import type { AiRecommendationCardItem, AiRecommendationCardResponse } from '../types'
import AiRecommendationCardSection from './AiRecommendationCardSection.vue'

const etf = (ticker: string, overrides: Partial<AiRecommendationCardItem> = {}) => ({
  ticker,
  name: `테스트ETF ${ticker}`,
  totalFee: 0.0005,
  riskLevel: 4,
  assetClass: 'STOCK' as const,
  region: 'US' as const,
  topHoldings: ['구성A', '구성B', '구성C'],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
  ...overrides,
})
const card = (
  overrides: Partial<AiRecommendationCardResponse> = {},
): AiRecommendationCardResponse => ({
  hasRecommendationFactor: true,
  hasRiskProfile: true,
  interestEtfStatus: 'NO_INTEREST_ETF',
  items: [etf('000001'), etf('000002'), etf('000003')],
  ...overrides,
})

function render(response: AiRecommendationCardResponse, q?: string) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:p(.*)*', component: { template: '<div />' } }],
  })
  return mount(AiRecommendationCardSection, {
    props: {
      view: aiRecommendationCardView(response),
      isPending: false,
      isError: false,
      resultPath: '/test/result',
      q,
    },
    global: { plugins: [router] },
  })
}

const cards = (wrapper: ReturnType<typeof render>) =>
  wrapper.findAll('ul[aria-label="AI 추천 ETF"] > li')

describe('AI 추천 카드 영역', () => {
  it('추천 점수 상위 ETF를 받은 순서대로 3개까지 보여 주고 상세로 연결한다', () => {
    const wrapper = render(card())
    expect(cards(wrapper).map((li) => li.find('a').text())).toEqual([
      '테스트ETF 000001',
      '테스트ETF 000002',
      '테스트ETF 000003',
    ])
    expect(cards(wrapper)[0]!.find('a').attributes('href')).toBe('/etf/000001')
  })

  it('카드에 종목코드·총보수·상위 구성종목·데이터 기준일을 보여 준다', () => {
    const first = cards(render(card()))[0]!
    expect(first.text()).toContain('000001')
    expect(first.find('[data-total-fee]').text()).toBe('0.05%')
    expect(first.find('[data-holdings]').text()).toBe('구성A · 구성B · 구성C')
    expect(first.find('[data-base-date]').text()).toBe('데이터 기준일 2026.12.10')
  })

  it('위험 수준은 숫자 없이 상세와 같은 공용 게이지의 짧은 형으로 보여 준다', () => {
    const first = cards(render(card()))[0]!
    const gauge = first.findComponent(BaseRiskGauge)
    expect(gauge.props('riskLevel')).toBe(4)
    expect(gauge.props('variant')).toBe('short')
    expect(first.find('[data-label]').text()).toBe('보통')
    expect(first.findAll('[data-cell="on"]')).toHaveLength(3)
    expect(first.find('[data-cell="on"]').classes()).toContain('bg-risk-4')
    expect(first.text()).not.toMatch(/[1-6]단계/)
  })

  it('분류 태그는 자산 유형과, 주식이면 투자 지역 값으로 보여 준다', () => {
    const wrapper = render(
      card({ items: [etf('000001'), etf('000002', { assetClass: 'BOND', region: null })] }),
    )
    expect(cards(wrapper).map((li) => li.find('[data-class-tag]').text())).toEqual([
      '주식·미국',
      '채권',
    ])
  })

  it('자산 유형이나 구성종목이 비면 -로 보여 준다', () => {
    const first = cards(
      render(card({ items: [etf('000001', { assetClass: null, region: null, topHoldings: [] })] })),
    )[0]!
    // '-'와 '데이터 미확인' 툴팁 (FE 컨벤션 빈 값 표시)
    expect(first.find('[data-class-tag]').text()).toBe('-데이터 미확인')
    expect(first.find('[data-holdings]').text()).toBe('-데이터 미확인')
  })

  it('카드에 찜 버튼·찜 표시와 더 보기가 없다', () => {
    const wrapper = render(card())
    expect(wrapper.find('[aria-pressed]').exists()).toBe(false)
    expect(wrapper.text()).not.toMatch(/찜|관심 등록|더 보기/)
    expect(
      wrapper.findAll('button').filter((b) => !b.attributes('aria-label')?.includes('위험')),
    ).toHaveLength(0)
  })

  it('추천 요소가 없으면 ETF 대신 테스트 안내를 보여 준다', () => {
    const wrapper = render(
      card({ hasRecommendationFactor: false, hasRiskProfile: false, items: [] }),
    )
    expect(wrapper.find('[data-test-guide]').exists()).toBe(true)
    expect(wrapper.find('[data-test-guide] a').attributes('href')).toBe('/test')
    expect(cards(wrapper)).toHaveLength(0)
  })

  it('추천 요소가 있는데 남은 ETF가 없으면 카드를 띄우지 않는다', () => {
    expect(
      render(card({ items: [] }))
        .find('section')
        .exists(),
    ).toBe(false)
  })

  it('남은 ETF가 없어도 관심 ETF 반영 대기 안내는 보여 준다', () => {
    const wrapper = render(card({ interestEtfStatus: 'INTEREST_ETF_PENDING', items: [] }))
    expect(wrapper.find('[data-pending]').exists()).toBe(true)
    expect(cards(wrapper)).toHaveLength(0)
  })

  it('관심 ETF가 반영 대기이면 대기 안내를 함께 보여 준다', () => {
    const wrapper = render(card({ interestEtfStatus: 'INTEREST_ETF_PENDING' }))
    expect(wrapper.find('[data-pending]').exists()).toBe(true)
    expect(wrapper.find('[data-reflection]').text()).toBe('내 유형을 반영했어요')
    expect(wrapper.find('a[data-reflection]').attributes('href')).toBe('/test/result')
  })

  it("'관심 ETF를 반영했어요'만 있으면 눌러도 이동하지 않는다", () => {
    const wrapper = render(card({ hasRiskProfile: false, interestEtfStatus: 'REFLECTED' }))
    expect(wrapper.find('[data-reflection]').element.tagName).toBe('SPAN')
  })

  describe('검색 중 (MVP-L06·S02)', () => {
    it("제목이 ''OO' 중 나에게 맞는 ETF'로 바뀐다", () => {
      const wrapper = render(card(), 'KODEX 200')
      expect(wrapper.find('h2').text()).toBe("'KODEX 200' 중 나에게 맞는 ETF")
      expect(cards(wrapper)).toHaveLength(3)
    })

    it('검색 중이 아니면 제목은 AI 추천이다', () => {
      expect(render(card()).find('h2').text()).toBe('AI 추천')
    })

    it('남은 후보가 1~2개면 그만큼만 보인다', () => {
      expect(cards(render(card({ items: [etf('000001'), etf('000002')] }), 'KODEX'))).toHaveLength(
        2,
      )
      expect(cards(render(card({ items: [etf('000001')] }), 'KODEX'))).toHaveLength(1)
    })

    it('남은 후보가 없으면 카드 자리에 아무것도 없다', () => {
      expect(
        render(card({ items: [] }), 'KODEX')
          .find('section')
          .exists(),
      ).toBe(false)
    })

    it('추천 요소가 없으면 큰 테스트 안내 대신 검색어가 들어간 한 줄 테스트 문구를 보여 준다', () => {
      const wrapper = render(
        card({ hasRecommendationFactor: false, hasRiskProfile: false, items: [] }),
        'KODEX',
      )
      const line = wrapper.find('[data-search-test-guide]')
      expect(line.text()).toBe(
        "투자 성향 테스트를 하면 'KODEX' 중 나에게 맞는 ETF를 골라 드려요 · 테스트하기",
      )
      expect(line.find('a').attributes('href')).toBe('/test')
      expect(wrapper.find('[data-test-guide]').exists()).toBe(false)
      expect(wrapper.find('h2').exists()).toBe(false)
    })

    it('추천 요소가 없고 관심 ETF가 반영 대기이면 한 줄 문구와 반영 대기 안내를 함께 보여 준다', () => {
      const wrapper = render(
        card({
          hasRecommendationFactor: false,
          hasRiskProfile: false,
          interestEtfStatus: 'INTEREST_ETF_PENDING',
          items: [],
        }),
        'KODEX',
      )
      expect(wrapper.find('[data-search-test-guide]').exists()).toBe(true)
      expect(wrapper.find('[data-pending]').exists()).toBe(true)
    })
  })
})
