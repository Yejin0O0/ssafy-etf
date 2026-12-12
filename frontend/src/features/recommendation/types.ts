import type { components, operations } from '@/shared/api/schema'

export type AiRecommendationCardResponse = components['schemas']['AiRecommendationCardResponse']
export type AiRecommendationCardItem = components['schemas']['AiRecommendationCardItem']
/** 비회원이 카드 요청에 실어 보내는 테스트 결과 세 값 (MVP-L03 보충) */
export type GuestCardInput = NonNullable<
  operations['getAiRecommendationCard']['parameters']['query']
>
export type TestResultEtfCandidatesResponse =
  components['schemas']['TestResultEtfCandidatesResponse']
/** 결과 페이지 후보 요청에 싣는 화면 결과의 세 값 (MVP-T05) */
export type TestResultCandidatesInput =
  operations['getTestResultEtfCandidates']['parameters']['query']
