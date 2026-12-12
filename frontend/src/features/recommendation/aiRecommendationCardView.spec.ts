import { describe, expect, it } from 'vitest'
import { aiRecommendationCardView, guestCardInput } from './aiRecommendationCardView'
import type { AiRecommendationCardResponse } from './types'

const item = {
  ticker: '000001',
  name: '테스트ETF',
  totalFee: 0.0005,
  riskLevel: 4,
  assetClass: 'STOCK' as const,
  region: 'DOMESTIC' as const,
  topHoldings: [],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
}
const card = (overrides: Partial<AiRecommendationCardResponse>): AiRecommendationCardResponse => ({
  hasRecommendationFactor: true,
  hasRiskProfile: true,
  interestEtfStatus: 'NO_INTEREST_ETF',
  items: [item],
  ...overrides,
})

describe('aiRecommendationCardView', () => {
  it('추천 요소가 없으면 ETF 대신 테스트 안내다', () => {
    const view = aiRecommendationCardView(
      card({ hasRecommendationFactor: false, hasRiskProfile: false, items: [] }),
    )
    expect(view.kind).toBe('test-guide')
  })

  it('추천 요소가 있는데 필터 뒤 남은 ETF가 없으면 카드를 띄우지 않는다', () => {
    expect(aiRecommendationCardView(card({ items: [] })).kind).toBe('hidden')
  })

  it('ETF가 있으면 최대 3개만 보여 준다', () => {
    const view = aiRecommendationCardView(
      card({
        items: [item, { ...item, ticker: '2' }, { ...item, ticker: '3' }, { ...item, ticker: '4' }],
      }),
    )
    expect(view.kind === 'cards' && view.items.map((i) => i.ticker)).toEqual(['000001', '2', '3'])
  })

  it.each([
    [true, 'NO_INTEREST_ETF', '내 유형을 반영했어요', false],
    [false, 'REFLECTED', '관심 ETF를 반영했어요', false],
    [true, 'REFLECTED', '내 유형과 관심 ETF를 반영했어요', false],
    [true, 'INTEREST_ETF_PENDING', '내 유형을 반영했어요', true],
  ] as const)(
    '테스트 결과 %s, 관심 ETF %s이면 "%s"를 보여 주고 반영 대기 안내는 %s다 (MVP-L05)',
    (hasRiskProfile, interestEtfStatus, label, pending) => {
      const view = aiRecommendationCardView(card({ hasRiskProfile, interestEtfStatus }))
      expect(view.reflection).toBe(label)
      expect(view.interestEtfPending).toBe(pending)
    },
  )

  it('테스트 결과 없이 관심 ETF가 반영 대기이면 테스트 안내와 반영 대기 안내를 함께 보여 준다', () => {
    const view = aiRecommendationCardView(
      card({
        hasRecommendationFactor: false,
        hasRiskProfile: false,
        interestEtfStatus: 'INTEREST_ETF_PENDING',
        items: [],
      }),
    )
    expect(view.kind).toBe('test-guide')
    expect(view.interestEtfPending).toBe(true)
    expect(view.reflection).toBeNull()
  })
})

describe('guestCardInput', () => {
  it('탭에 결과가 없으면 아무 값도 보내지 않는다(빈 문자열이 아니다)', () => {
    expect(guestCardInput(null)).toEqual({})
  })

  it('탭의 결과에서 유형 코드·투자 기간·관심 분야만 보낸다', () => {
    expect(
      guestCardInput({
        resultId: 'r',
        profileType: 'S-M-I',
        investmentPeriod: '3년+',
        interestTopic: 'AI·기술',
        riskLimit: 2,
        questionVersion: 1,
        axes: [],
      }),
    ).toEqual({ profileType: 'S-M-I', investmentPeriod: '3년+', interestTopic: 'AI·기술' })
  })
})
