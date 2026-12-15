import { describe, expect, it } from 'vitest'

import { ratingSummary } from './ratingSummary'
import type { EtfRatingResult } from './types'

const result = (overrides: Partial<EtfRatingResult> = {}): EtfRatingResult => ({
  totalCount: 6,
  likeCount: 4,
  demoIncluded: false,
  myRating: null,
  ...overrides,
})

describe('ratingSummary', () => {
  it('5명 이상이면 좋게 평가한 비율을 정수로 반올림해 보여준다 (6명 중 4명은 67%)', () => {
    expect(ratingSummary(result()).text).toBe(
      '보유해 본 6명 중 67%가 좋게 평가했어요 (본인 응답 기준)',
    )
  })

  it('딱 5명이면 비율을 보여주고, 반올림은 0.5에서 올린다', () => {
    expect(ratingSummary(result({ totalCount: 5, likeCount: 3 })).text).toBe(
      '보유해 본 5명 중 60%가 좋게 평가했어요 (본인 응답 기준)',
    )
    expect(ratingSummary(result({ totalCount: 8, likeCount: 1 })).text).toContain('13%')
  })

  it('좋아요가 없으면 0%, 모두 좋아요면 100%다', () => {
    expect(ratingSummary(result({ totalCount: 7, likeCount: 0 })).text).toContain('7명 중 0%')
    expect(ratingSummary(result({ totalCount: 7, likeCount: 7 })).text).toContain('7명 중 100%')
  })

  it('5명 미만이면 비율을 숨기고 인원만 알려준다', () => {
    expect(ratingSummary(result({ totalCount: 4, likeCount: 4 })).text).toBe(
      '아직 평가가 적어요 (4명)',
    )
    expect(ratingSummary(result({ totalCount: 0, likeCount: 0 })).text).toBe(
      '아직 평가가 적어요 (0명)',
    )
  })

  it('시연용 예시 평가가 들어 있으면 그 표시를 함께 준다', () => {
    expect(ratingSummary(result({ demoIncluded: true })).demoNotice).toBe('시연용 예시 평가 포함')
    expect(
      ratingSummary(result({ demoIncluded: true, totalCount: 2, likeCount: 1 })).demoNotice,
    ).toBe('시연용 예시 평가 포함')
  })

  it('예시 평가가 없으면 표시도 없다', () => {
    expect(ratingSummary(result()).demoNotice).toBeNull()
  })
})
