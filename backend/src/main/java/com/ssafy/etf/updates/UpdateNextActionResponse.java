package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식 상세의 다음 행동 (UPD-05 보충 '다음 행동').
 *
 * @param etf 이어 갈 ETF. BASE_RATE_CONCEPT는 null
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateNextActionResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "종류")
	UpdateNextActionType type,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "이어 갈 ETF. BASE_RATE_CONCEPT는 null")
	UpdateEtfResponse etf) {
// @formatter:on
}
