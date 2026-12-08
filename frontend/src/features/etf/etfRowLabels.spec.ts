import { describe, expect, it } from 'vitest'
import { etfClassTag, etfLeverageBadge } from './etfRowLabels'

// 분류 태그: 자산 유형 1개, 주식이면 투자 지역도 함께 (MVP-L01 보충, 분류 규칙 결측 처리)
describe('etfClassTag', () => {
  it('주식이면 투자 지역을 함께 쓴다', () => {
    expect(etfClassTag('주식', '미국')).toBe('주식·미국')
  })

  it('주식이 아니면 자산 유형만 쓴다', () => {
    expect(etfClassTag('채권', '국내')).toBe('채권')
  })

  it('주식인데 투자 지역이 없으면 투자 지역 자리에 -를 쓴다', () => {
    expect(etfClassTag('주식', null)).toBe('주식·-')
  })

  it('자산 유형이 없으면 -로 표시한다', () => {
    expect(etfClassTag(null, '국내')).toBe('-')
  })
})

// 레버리지·인버스 배지: 추종 배수로 판단한다 (용어집 '레버리지·인버스 배지')
describe('etfLeverageBadge', () => {
  it('추종 배수가 1보다 크면 레버리지다', () => {
    expect(etfLeverageBadge(2)).toBe('레버리지')
  })

  it('추종 배수가 음수면 인버스다', () => {
    expect(etfLeverageBadge(-1)).toBe('인버스')
  })

  it('추종 배수가 -2여도 인버스 배지 하나만 붙인다', () => {
    expect(etfLeverageBadge(-2)).toBe('인버스')
  })

  it('추종 배수가 1이면 배지가 없다', () => {
    expect(etfLeverageBadge(1)).toBeNull()
  })

  it('추종 배수가 없으면 배지를 붙이지 않는다', () => {
    expect(etfLeverageBadge(null)).toBeNull()
  })
})
