package com.ssafy.etf.recommendation;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 테스트 결과 페이지의 유형 기반 후보 (MVP-T05·L06). 항목은 AI 추천 카드와 같다. 비면 카드 영역을 띄우지 않는다.
 */
public record TestResultEtfCandidatesResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = ITEMS) List<AiRecommendationCardItem> items) {

	static final String ITEMS = "성향 점수 상위 최대 3개";

	public TestResultEtfCandidatesResponse {
		items = List.copyOf(items);
	}
}
