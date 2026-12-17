package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 주요 종목 겹침 ETF 한 행 (CMP-03). 비율은 소수다 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record HoldingOverlapCandidate(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "229200") String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "KODEX 코스닥150") String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "현금·파생을 뺀 상위 10개 중 같은 종목 수(3~10)", example = "6") int overlapCount,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "겹친 종목 중 기준 ETF 순위 순 앞 2개 종목명(한글명 우선). 이름이 없는 종목은 건너뛰어 0~2개다",
		example = "[\"삼성전자\", \"SK하이닉스\"]") List<String> overlapNames,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "총보수(소수)", example = "0.0015") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "순자산총액(원)", example = "310000000000") Long netAssets) {
// @formatter:on
}
