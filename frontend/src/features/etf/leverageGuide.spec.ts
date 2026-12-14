import { describe, expect, it } from 'vitest'

import { leverageGuide } from './leverageGuide'

// MVP-D05: 레버리지·인버스 ETF의 배수 안내 배지 문구. 배수는 ETFro 추종 배수다
describe('leverageGuide', () => {
  it('2배 레버리지는 지수 하루 수익률의 2배를 따라간다고 안내한다', () => {
    expect(leverageGuide(2)).toBe('지수 하루 수익률의 2배를 따라가요')
  })

  it('소수 배수는 그대로 쓴다', () => {
    expect(leverageGuide(1.5)).toBe('지수 하루 수익률의 1.5배를 따라가요')
  })

  it('-1배 인버스는 지수 하루 수익률을 반대로 따라간다고 안내한다', () => {
    expect(leverageGuide(-1)).toBe('지수 하루 수익률을 반대로 따라가요')
  })

  it('-2배 인버스는 반대 방향 2배를 따라간다고 안내한다', () => {
    expect(leverageGuide(-2)).toBe('지수 하루 수익률의 반대 방향 2배를 따라가요')
  })

  it('1배는 안내하지 않는다', () => {
    expect(leverageGuide(1)).toBeNull()
  })

  it('추종 배수를 모르면 안내하지 않는다', () => {
    expect(leverageGuide(null)).toBeNull()
  })
})
