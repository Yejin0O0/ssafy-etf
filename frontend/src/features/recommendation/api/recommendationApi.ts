import { apiPath, http } from '@/shared/api'
import type {
  AiRecommendationCardQuery,
  AiRecommendationCardResponse,
  TestResultCandidatesInput,
  TestResultEtfCandidatesResponse,
} from '../types'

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

/**
 * 테스트 결과 페이지의 유형 기반 후보 (MVP-T05). 로그인과 상관없이 보낸 값으로만 고르므로 토큰을 싣지 않는다
 */
export async function fetchTestResultEtfCandidates(
  input: TestResultCandidatesInput,
  signal?: AbortSignal,
): Promise<TestResultEtfCandidatesResponse> {
  return (
    await http.get(apiPath('get', '/api/v1/etf-recommendations/test-result'), {
      params: input,
      signal,
      authIndependent: true,
      skipAuthRefresh: true,
    })
  ).data
}
