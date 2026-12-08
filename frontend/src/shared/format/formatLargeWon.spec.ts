import { describe, expect, it } from 'vitest'
import { formatLargeWon } from './formatLargeWon'

// 순자산총액·거래대금처럼 큰 금액 (MVP-L01 보충, 디자인 시스템 '숫자 표시')
describe('formatLargeWon', () => {
  it('1조 원 미만은 억 원 단위로 쉼표를 찍는다', () => {
    expect(formatLargeWon(123_400_000_000)).toBe('1,234억 원')
  })

  it('억 원 아래 자리는 반올림한다', () => {
    expect(formatLargeWon(123_450_000_000)).toBe('1,235억 원')
  })

  it('1조 원 이상은 조 원 단위로 소수 첫째 자리까지 쓴다', () => {
    expect(formatLargeWon(5_230_000_000_000)).toBe('5.2조 원')
  })

  it('조 원이 딱 떨어져도 소수 첫째 자리를 쓴다', () => {
    expect(formatLargeWon(12_000_000_000_000)).toBe('12.0조 원')
  })

  it('억 원으로 반올림해 1조 원이 되면 조 원으로 쓴다', () => {
    expect(formatLargeWon(999_960_000_000)).toBe('1.0조 원')
  })

  it('조 원은 억 원으로 반올림한 값이 아니라 원금액에서 반올림한다', () => {
    expect(formatLargeWon(1_049_960_000_000)).toBe('1.0조 원')
  })

  it('0은 0억 원이다', () => {
    expect(formatLargeWon(0)).toBe('0억 원')
  })

  it('값이 없으면 -로 표시한다 (결측 사유: 미확인)', () => {
    expect(formatLargeWon(null)).toBe('-')
  })
})
