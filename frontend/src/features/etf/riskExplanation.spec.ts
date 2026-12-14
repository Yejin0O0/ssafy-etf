import { describe, expect, it } from 'vitest'

import { riskExplanation } from './riskExplanation'

// MVP-D05 보충: 산출 방식(method)으로 설명을 고른다. 156·155·52·51개 경계는 BE가 method로 정해 보낸다
describe('riskExplanation', () => {
  it('STANDARD면 최근 3년 동안의 가격 변동으로 계산했다고 설명하고 대체 기준이 아니다', () => {
    expect(riskExplanation('STANDARD')).toEqual({
      text: '최근 3년 동안 가격이 오르내린 폭을 바탕으로 계산했어요.',
      isFallback: false,
    })
  })

  it('SHORT_HISTORY면 확보된 기간의 가격 변동으로 계산했다고 설명하고 대체 기준이다', () => {
    expect(riskExplanation('SHORT_HISTORY')).toEqual({
      text: '확보된 기간의 가격 변동을 바탕으로 계산했어요.',
      isFallback: true,
    })
  })

  it('ASSET_CLASS면 자산 유형 등을 바탕으로 표시했다고 설명하고 대체 기준이다', () => {
    expect(riskExplanation('ASSET_CLASS')).toEqual({
      text: '가격 이력이 짧아 ETF의 자산 유형 등을 바탕으로 표시했어요.',
      isFallback: true,
    })
  })

  it('산출 방식이 없으면 설명이 없다', () => {
    expect(riskExplanation(null)).toBeNull()
  })
})
