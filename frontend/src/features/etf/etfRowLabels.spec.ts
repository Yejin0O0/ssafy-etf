import { describe, expect, it } from 'vitest'
import { etfClassTag, etfLeverageBadge } from './etfRowLabels'

// 분류 태그: 자산 유형 1개, 주식이면 투자 지역도 함께 (MVP-L01 보충, 분류 규칙 결측 처리).
// API는 ERD 코드 값(STOCK·US 등)을 주고, 화면 문구로 바꾸는 것은 이 함수다
describe('etfClassTag', () => {
  it('주식(STOCK)이면 투자 지역을 함께 쓴다', () => {
    expect(etfClassTag('STOCK', 'US')).toEqual({ text: '주식·미국', missing: false })
  })

  it('주식이 아니면 자산 유형만 쓴다', () => {
    expect(etfClassTag('BOND', 'DOMESTIC')).toEqual({ text: '채권', missing: false })
  })

  it.each([
    ['COMMODITY', '원자재'],
    ['REAL_ESTATE', '부동산'],
    ['CURRENCY', '통화'],
    ['MIXED', '혼합'],
    ['OTHER', '기타'],
  ] as const)('%s는 %s로 쓴다', (code, label) => {
    expect(etfClassTag(code, null).text).toBe(label)
  })

  it('기타 해외(OTHER_OVERSEAS) 주식은 주식·기타 해외다', () => {
    expect(etfClassTag('STOCK', 'OTHER_OVERSEAS').text).toBe('주식·기타 해외')
  })

  it('주식인데 투자 지역이 없으면 투자 지역 자리에 -를 쓰고 결측으로 본다', () => {
    expect(etfClassTag('STOCK', null)).toEqual({ text: '주식·-', missing: true })
  })

  it('자산 유형이 없으면 -로 표시한다', () => {
    expect(etfClassTag(null, 'DOMESTIC')).toEqual({ text: '-', missing: true })
  })

  it('명세에 없는 자산 유형 코드가 오면 코드를 보이지 않고 -로 표시한다', () => {
    expect(etfClassTag('UNKNOWN' as never, null)).toEqual({ text: '-', missing: true })
  })

  it('명세에 없는 투자 지역 코드가 오면 투자 지역 자리를 -로 표시한다', () => {
    expect(etfClassTag('STOCK', 'MARS' as never)).toEqual({ text: '주식·-', missing: true })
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
