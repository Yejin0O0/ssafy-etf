import type { GuestRiskProfileResult } from '@/features/risk-profile'
import type {
  AiRecommendationCardItem,
  AiRecommendationCardResponse,
  GuestCardInput,
} from './types'

/** AI 추천 카드에 보여 주는 ETF 수. 더 보기는 없다 (MVP-L06) */
export const AI_RECOMMENDATION_CARD_SIZE = 3

export type AiRecommendationCardView = {
  /** test-guide: ETF 대신 테스트 안내, hidden: 카드를 띄우지 않음, cards: ETF 카드 */
  kind: 'test-guide' | 'hidden' | 'cards'
  items: AiRecommendationCardItem[]
  /** 추천 영역 표시 (MVP-L05 표). 반영한 추천 요소가 없으면 null */
  reflection: string | null
  /** 유형이 들어간 표시라 결과 페이지로 연결한다. '관심 ETF를 반영했어요'만 있으면 거짓 */
  reflectionLinksToResult: boolean
  /** 관심 ETF는 있지만 사용 가능한 임베딩이 없다. 반영 대기 안내를 함께 보여 준다 */
  interestEtfPending: boolean
}

/** 카드 응답을 화면 상태로 바꾼다 (MVP-L05·L06) */
export function aiRecommendationCardView(
  card: AiRecommendationCardResponse,
): AiRecommendationCardView {
  const interestReflected = card.interestEtfStatus === 'REFLECTED'
  const reflection =
    card.hasRiskProfile && interestReflected
      ? '내 유형과 관심 ETF를 반영했어요'
      : card.hasRiskProfile
        ? '내 유형을 반영했어요'
        : interestReflected
          ? '관심 ETF를 반영했어요'
          : null
  const items = card.items.slice(0, AI_RECOMMENDATION_CARD_SIZE)
  return {
    kind: !card.hasRecommendationFactor ? 'test-guide' : items.length === 0 ? 'hidden' : 'cards',
    items,
    reflection,
    reflectionLinksToResult: card.hasRiskProfile,
    interestEtfPending: card.interestEtfStatus === 'INTEREST_ETF_PENDING',
  }
}

/**
 * 비회원 카드 요청 값 (MVP-L03 보충). 탭에 결과가 없으면 아무것도 보내지 않는다.
 * 빈 문자열은 '결과 없음'이 아니라 요청 오류(INVALID_INPUT)가 된다
 */
export function guestCardInput(result: GuestRiskProfileResult | null): GuestCardInput {
  if (!result) return {}
  const { profileType, investmentPeriod, interestTopic } = result
  return { profileType, investmentPeriod, interestTopic }
}
