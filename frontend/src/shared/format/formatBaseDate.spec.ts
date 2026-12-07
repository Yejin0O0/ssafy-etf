import { describe, expect, it } from 'vitest'
import { formatBaseDate } from './formatBaseDate'

// 기준일은 YYYY-MM-DD로 받는다 (공통 API 규약 4번)
describe('formatBaseDate', () => {
  it('YYYY.MM.DD로 표시한다', () => {
    expect(formatBaseDate('2026-12-04')).toBe('2026.12.04')
  })

  it('short면 "12월 4일"로 표시한다 (목록 상단 "OO월 OO일 종가 기준")', () => {
    expect(formatBaseDate('2026-12-04', { style: 'short' })).toBe('12월 4일')
  })

  it('값이 없거나 형식이 틀리면 -로 표시한다', () => {
    expect(formatBaseDate(null)).toBe('-')
    expect(formatBaseDate('2026/12/04')).toBe('-')
  })

  // 결측 사유가 미공개처럼 다르면 화면이 문구를 넘긴다 (FE 규약 '빈 값·누락값 표시')
  it('빈 값 문구를 넘기면 그 문구를 쓴다', () => {
    expect(formatBaseDate(null, { missing: '미공개' })).toBe('미공개')
  })
})
