package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식 해설의 용어 풀이 하나.
 */
public record UpdateExplanationTermResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "용어") String term,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "초보자용 풀이") String description) {
}
