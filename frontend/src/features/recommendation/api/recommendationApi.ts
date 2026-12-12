import { apiPath, http } from '@/shared/api'
import type { AiRecommendationCardResponse, GuestCardInput } from '../types'

/** AI 추천 카드 (MVP-L06). 회원은 토큰으로 계정의 추천 요소를 쓰고 input은 비운다 */
export async function fetchAiRecommendationCard(
  input: GuestCardInput,
  signal?: AbortSignal,
): Promise<AiRecommendationCardResponse> {
  return (await http.get(apiPath('get', '/api/v1/etf-recommendations'), { params: input, signal }))
    .data
}
