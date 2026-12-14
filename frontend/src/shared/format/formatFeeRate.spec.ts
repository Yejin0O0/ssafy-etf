import { describe, expect, it } from 'vitest'

import { formatFeeRate } from './formatFeeRate'

// 입력은 소수 비율이다. 0.0045 = 0.45% (공통 API 규약 4번). 상세 비용 영역에서 쓴다 (MVP-D04)
describe('formatFeeRate', () => {
  it('소수점 넷째 자리까지 %로 표시하고 끝의 0은 뺀다', () => {
    expect(formatFeeRate(0.0045)).toBe('0.45%')
    expect(formatFeeRate(0.0015)).toBe('0.15%')
  })

  it('미국 지수 ETF처럼 아주 작은 보수도 0.01%로 뭉개지 않는다', () => {
    expect(formatFeeRate(0.000068)).toBe('0.0068%')
  })

  it('넷째 자리 아래는 반올림한다', () => {
    expect(formatFeeRate(0.00123456)).toBe('0.1235%')
    expect(formatFeeRate(0.00123449)).toBe('0.1234%')
    expect(formatFeeRate(0.0012345)).toBe('0.1235%')
  })

  it('표시 자릿수에서 0으로 반올림되는 양수는 0%와 구분한다', () => {
    expect(formatFeeRate(0.00000001)).toBe('0.0001% 미만')
    expect(formatFeeRate(0.0000005)).toBe('0.0001%')
  })

  it('0은 -가 아니라 0%로 표시한다', () => {
    expect(formatFeeRate(0)).toBe('0%')
  })

  it('값이 없으면 -로 표시한다 (결측 사유: 미확인)', () => {
    expect(formatFeeRate(null)).toBe('-')
  })
})
