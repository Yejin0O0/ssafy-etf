package com.ssafy.etf.riskprofile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** 문항 하나의 답 (MVP-T03·T04). */
public record RiskProfileAnswer(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "q01") @NotBlank String questionId,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "q01-1") @NotBlank String optionId) {
}
