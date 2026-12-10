package com.ssafy.etf.riskprofile;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 투자성향 테스트 문항 목록 (MVP-T02). 표시 순서대로 items에 담고, 축·판정값 같은 채점 정보는 담지 않는다.
 */
public record RiskProfileQuestionListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = VERSION, example = "1") int questionVersion,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = ORDER) List<RiskProfileQuestionItem> items) {

	private static final String VERSION = "문항 버전. 제출할 때 그대로 보낸다";
	private static final String ORDER = "표시 순서. 판정 문항 9개가 섞여 오고 보조 문항 q10·q11이 마지막이다";

	static RiskProfileQuestionListResponse from(RiskProfileQuestions questions) {
		return new RiskProfileQuestionListResponse(questions.questionVersion(),
			questions.questions().stream().map(RiskProfileQuestionItem::from).toList());
	}
}
