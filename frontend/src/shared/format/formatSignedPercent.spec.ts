import { describe, expect, it } from 'vitest'
import { formatSignedPercent } from './formatSignedPercent'

// 등락률처럼 부호가 뜻을 가지는 비율. 하락 부호는 마이너스 기호(−, U+2212)를 쓴다.
describe('formatSignedPercent', () => {
  it('상승은 +를 붙인다', () => {
    expect(formatSignedPercent(0.0123)).toBe('+1.23%')
  })

  it('하락은 −(U+2212)를 붙인다', () => {
    expect(formatSignedPercent(-0.0045)).toBe('−0.45%')
  })

  it('0은 부호 없이 0.00%다', () => {
    expect(formatSignedPercent(0)).toBe('0.00%')
  })

  it('반올림해서 0.00%가 되는 값도 부호를 붙이지 않는다', () => {
    expect(formatSignedPercent(-0.00001)).toBe('0.00%')
  })

  it('값이 없으면 -로 표시한다 (결측 사유: 미확인)', () => {
    expect(formatSignedPercent(null)).toBe('-')
  })

  // 결측 사유가 미공개처럼 다르면 화면이 문구를 넘긴다 (FE 규약 '빈 값·누락값 표시')
  it('빈 값 문구를 넘기면 그 문구를 쓴다', () => {
    expect(formatSignedPercent(null, { missing: '미공개' })).toBe('미공개')
  })
})
