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

  describe('계산 기간 (MVP-D05 보충)', () => {
    const period = { start: '2025-01-03', end: '2026-12-04' }

    it('SHORT_HISTORY에 두 날짜가 다 있으면 설명 뒤에 (YYYY.MM.DD ~ YYYY.MM.DD)가 붙는다', () => {
      expect(riskExplanation('SHORT_HISTORY', period)?.text).toBe(
        '확보된 기간의 가격 변동을 바탕으로 계산했어요. (2025.01.03 ~ 2026.12.04)',
      )
    })

    it('STANDARD·ASSET_CLASS는 날짜가 있어도 기간을 붙이지 않는다', () => {
      expect(riskExplanation('STANDARD', period)?.text).toBe(
        '최근 3년 동안 가격이 오르내린 폭을 바탕으로 계산했어요.',
      )
      expect(riskExplanation('ASSET_CLASS', period)?.text).toBe(
        '가격 이력이 짧아 ETF의 자산 유형 등을 바탕으로 표시했어요.',
      )
    })

    it('SHORT_HISTORY인데 날짜가 없거나 하나만 있으면 설명만 보인다', () => {
      const text = '확보된 기간의 가격 변동을 바탕으로 계산했어요.'
      expect(riskExplanation('SHORT_HISTORY', { start: null, end: null })?.text).toBe(text)
      expect(riskExplanation('SHORT_HISTORY', { start: '2025-01-03', end: null })?.text).toBe(text)
      expect(riskExplanation('SHORT_HISTORY', { start: null, end: '2026-12-04' })?.text).toBe(text)
    })
  })
})
