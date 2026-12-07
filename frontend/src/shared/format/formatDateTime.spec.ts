import { describe, expect, it } from 'vitest'
import { formatPostDate } from './formatDateTime'

describe('formatPostDate', () => {
  it('ISO 날짜시간을 YYYY.MM.DD로 표시한다', () => {
    expect(formatPostDate('2026-12-07T19:00:00+09:00')).toBe('2026.12.07')
  })

  it('월·일을 두 자리로 표시한다', () => {
    expect(formatPostDate('2026-01-05T00:00:00+09:00')).toBe('2026.01.05')
  })

  it('값이 null이면 -를 반환한다', () => {
    expect(formatPostDate(null)).toBe('-')
  })

  it('유효하지 않은 문자열이면 -를 반환한다', () => {
    expect(formatPostDate('not-a-date')).toBe('-')
  })

  it('missing 옵션으로 빈 값 문구를 바꿀 수 있다', () => {
    expect(formatPostDate(null, { missing: '날짜 없음' })).toBe('날짜 없음')
  })
})
