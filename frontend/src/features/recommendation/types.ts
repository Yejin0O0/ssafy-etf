import type { components, operations } from '@/shared/api/schema'

export type AiRecommendationCardResponse = components['schemas']['AiRecommendationCardResponse']
export type AiRecommendationCardItem = components['schemas']['AiRecommendationCardItem']
/** 비회원이 카드 요청에 실어 보내는 테스트 결과 세 값 (MVP-L03 보충) */
export type GuestCardInput = NonNullable<
  operations['getAiRecommendationCard']['parameters']['query']
>
