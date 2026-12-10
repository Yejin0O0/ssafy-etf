package com.ssafy.etf.riskprofile;

import io.swagger.v3.oas.annotations.media.Schema;

/** 선택지 하나 (MVP-T02). 제출할 때 optionId를 보낸다. */
public record RiskProfileOptionItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "q01-1") String optionId,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String text) {

	static RiskProfileOptionItem from(RiskProfileQuestions.Option option) {
		return new RiskProfileOptionItem(option.optionId(), option.text());
	}
}
