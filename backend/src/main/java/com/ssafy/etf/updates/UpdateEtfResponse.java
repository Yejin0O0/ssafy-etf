package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식이 가리키는 ETF.
 */
public record UpdateEtfResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "종목코드") String ticker,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "ETF 이름") String name) {
}
