package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 최근 7일 변화 없는 관심 ETF 하나 (UPD-03). 상장 중인 ETF만 온다.
 */
public record UpdateQuietEtfResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "관심 ETF") UpdateEtfResponse etf,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "'ETF 변경 소식만 보여요'를 붙이는지") boolean etfChangesOnly) {
}
