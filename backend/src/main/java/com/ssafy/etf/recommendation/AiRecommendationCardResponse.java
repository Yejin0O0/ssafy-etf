package com.ssafy.etf.recommendation;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 추천 카드 (MVP-L05·L06).
 * <ul>
 *   <li>{@code hasRecommendationFactor}가 거짓이면 ETF 대신 투자 성향 테스트 안내를 보여 준다.</li>
 *   <li>참인데 {@code items}가 비면 카드를 띄우지 않는다.</li>
 *   <li>{@code interestEtfStatus}가 {@code INTEREST_ETF_PENDING}이면 관심 ETF 반영 대기 안내를 함께 보여 준다.</li>
 * </ul>
 */
public record AiRecommendationCardResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "추천 요소(테스트 결과, 임베딩이 있는 관심 ETF)가 하나라도 있는지") boolean hasRecommendationFactor,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "투자 성향 테스트 결과를 반영했는지") boolean hasRiskProfile,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "관심 ETF 반영 상태") SimilarityStatus interestEtfStatus,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "추천 점수 상위 최대 3개") List<AiRecommendationCardItem> items) {

	public AiRecommendationCardResponse {
		items = List.copyOf(items);
	}
}
