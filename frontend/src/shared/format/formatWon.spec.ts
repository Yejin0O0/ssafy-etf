import { describe, expect, it } from 'vitest'
import { formatWon } from './formatWon'

describe('formatWon', () => {
  it('세 자리마다 쉼표를 찍고 원을 붙인다', () => {
    expect(formatWon(10234)).toBe('10,234원')
  })

  it('소수 금액은 반올림해 정수 원으로 표시한다', () => {
    expect(formatWon(10234.5)).toBe('10,235원')
  })

  it('0은 0원이다', () => {
    expect(formatWon(0)).toBe('0원')
  })

  it('값이 없으면 -로 표시한다 (결측 사유: 미확인)', () => {
    expect(formatWon(null)).toBe('-')
  })

  // 결측 사유가 미공개처럼 다르면 화면이 문구를 넘긴다 (FE 규약 '빈 값·누락값 표시')
  it('빈 값 문구를 넘기면 그 문구를 쓴다', () => {
    expect(formatWon(null, { missing: '미공개' })).toBe('미공개')
  })
})
