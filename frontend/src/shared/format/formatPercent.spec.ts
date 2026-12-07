import { describe, expect, it } from 'vitest'
import { formatPercent } from './formatPercent'

// 입력은 소수 비율이다. 0.1234 = 12.34% (공통 API 규약 4번)
describe('formatPercent', () => {
  it('소수점 둘째 자리까지 %로 표시한다', () => {
    expect(formatPercent(0.1234)).toBe('12.34%')
  })

  it('보수처럼 작은 비율도 둘째 자리까지 표시한다', () => {
    expect(formatPercent(0.0045)).toBe('0.45%')
  })

  it('값이 없으면 -로 표시한다 (결측 사유: 미확인)', () => {
    expect(formatPercent(null)).toBe('-')
  })

  it('0은 -가 아니라 0.00%로 표시한다', () => {
    expect(formatPercent(0)).toBe('0.00%')
  })

  it('자릿수를 바꿀 수 있다', () => {
    expect(formatPercent(0.12345, { digits: 3 })).toBe('12.345%')
  })

  // 결측 사유가 미공개처럼 다르면 화면이 문구를 넘긴다 (FE 규약 '빈 값·누락값 표시')
  it('빈 값 문구를 넘기면 그 문구를 쓴다', () => {
    expect(formatPercent(null, { missing: '미공개' })).toBe('미공개')
  })
})
