import type { EtfRatingResult } from './types'

/** 이 인원 미만이면 긍정 비율을 숨긴다 (MVP-D09) */
export const MIN_RATING_COUNT = 5

export type RatingSummary = {
  /** 결과 문구 */
  text: string
  /** 시연용 예시 평가가 섞였을 때만 붙이는 표시 */
  demoNotice: string | null
}

/**
 * 평가 결과 문구 (MVP-D09). 5명 이상이면 좋아요 ÷ 전체를 정수 퍼센트로 반올림해 보여주고,
 * 5명 미만이면 비율을 숨기고 인원만 알린다. N과 5명 기준에는 시연용 예시 평가가 서버에서 이미 더해져 있다.
 */
export function ratingSummary({
  totalCount,
  likeCount,
  demoIncluded,
}: Pick<EtfRatingResult, 'totalCount' | 'likeCount' | 'demoIncluded'>): RatingSummary {
  const demoNotice = demoIncluded ? '시연용 예시 평가 포함' : null
  if (totalCount < MIN_RATING_COUNT) {
    return { text: `아직 평가가 적어요 (${totalCount}명)`, demoNotice }
  }
  const percent = Math.round((likeCount * 100) / totalCount)
  return {
    text: `보유해 본 ${totalCount}명 중 ${percent}%가 좋게 평가했어요 (본인 응답 기준)`,
    demoNotice,
  }
}
