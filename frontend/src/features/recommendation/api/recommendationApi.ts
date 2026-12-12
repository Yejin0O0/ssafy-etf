import { apiPath, http } from '@/shared/api'
import type { AiRecommendationCardQuery, AiRecommendationCardResponse } from '../types'

/**
 * AI 추천 카드 (MVP-L06). 회원은 토큰으로 계정의 추천 요소를 쓰고 비회원 세 값은 비운다.
 * 검색 중이면 검색어(q)로 카드 후보를 좁힌다 (MVP-S02)
 */
export async function fetchAiRecommendationCard(
  input: AiRecommendationCardQuery,
  signal?: AbortSignal,
): Promise<AiRecommendationCardResponse> {
  return (await http.get(apiPath('get', '/api/v1/etf-recommendations'), { params: input, signal }))
    .data
}
