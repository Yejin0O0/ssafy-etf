package com.ssafy.etf.etf;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** 같은 지수 ETF 한 행 (CMP-03). 비율은 소수다 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record SameIndexCandidate(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "102110") String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "TIGER 200") String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "비교에 쓴 기초지수명(KRX, 없으면 ETFro). 원문 그대로", example = "코스피 200") String indexName,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "총보수(소수)", example = "0.0005") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "순자산총액(원)", example = "7200000000000") Long netAssets,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "추종 배수. 기준 ETF와 같다", example = "1") BigDecimal yieldMultiple) {
// @formatter:on
}
