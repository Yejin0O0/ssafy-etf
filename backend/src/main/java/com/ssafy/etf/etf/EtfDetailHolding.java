package com.ssafy.etf.etf;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 구성종목 한 행 (MVP-D03). 비중은 소수이고, ETFro가 비중을 주지 않았으면 null(화면은 '미공개')이다.
 * 이름은 한글 이름(name_ko)을 먼저 쓰고 없으면 원본 이름을 쓴다. 둘 다 없으면 null이다.
 * {@code cashOrDerivative}는 현금·설정현금액이나 선물·스왑 같은 파생 계약처럼 종목이 아닌 행이다(구분 기준은 docs/data/field-mapping.md).
 */
public record EtfDetailHolding(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "순위") int rank,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "종목 이름") String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "비중") BigDecimal weight,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "현금·파생 행") boolean cashOrDerivative) {
}
