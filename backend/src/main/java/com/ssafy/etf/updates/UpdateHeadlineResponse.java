package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 상단 카드 (UPD-02).
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateHeadlineResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "UPDATE(고른 소식) 또는 CONCEPT(기본 개념 카드)")
	UpdateHeadlineType type,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "UPDATE만. 소식 상세와 같은 모양")
	UpdateDetailResponse update,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "CONCEPT만. 이번 주 기본 개념 카드 키")
	UpdateConceptCard conceptKey) {
// @formatter:on
}
