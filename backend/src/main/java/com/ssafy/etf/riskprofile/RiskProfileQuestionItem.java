package com.ssafy.etf.riskprofile;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 문항 하나 (MVP-T02). */
public record RiskProfileQuestionItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "q01") String questionId,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String text,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "표시 순서") List<RiskProfileOptionItem> options) {

	static RiskProfileQuestionItem from(RiskProfileQuestions.Question question) {
		return new RiskProfileQuestionItem(question.questionId(), question.text(),
			question.options().stream().map(RiskProfileOptionItem::from).toList());
	}
}
