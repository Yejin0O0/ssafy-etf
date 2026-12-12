package com.ssafy.etf.recommendation;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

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
	@Schema(requiredMode = REQUIRED, description = HAS_FACTOR) boolean hasRecommendationFactor,
	@Schema(requiredMode = REQUIRED, description = HAS_RISK_PROFILE) boolean hasRiskProfile,
	@Schema(requiredMode = REQUIRED, description = INTEREST_STATUS) SimilarityStatus interestEtfStatus,
	@Schema(requiredMode = REQUIRED, description = ITEMS) List<AiRecommendationCardItem> items) {

	static final String HAS_FACTOR = "추천 요소(테스트 결과, 임베딩이 있는 관심 ETF)가 하나라도 있는지";
	static final String HAS_RISK_PROFILE = "투자 성향 테스트 결과를 반영했는지";
	static final String INTEREST_STATUS = "관심 ETF 반영 상태";
	static final String ITEMS = "추천 점수 상위 최대 3개";

	public AiRecommendationCardResponse {
		items = List.copyOf(items);
	}
}
