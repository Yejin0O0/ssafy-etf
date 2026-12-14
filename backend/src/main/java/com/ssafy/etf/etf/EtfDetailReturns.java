package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 기간 수익률 영역 (MVP-D02·D07). ETFro returns_pct, 분배금 재투자 기준이고 비율은 소수다.
 * {@code delayed}는 그 종목의 ETFro 마지막 성공 수집일이 기대 기준일보다 1거래일 이상 늦은지다.
 */
public record EtfDetailReturns(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal oneMonth,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal threeMonth,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal oneYear,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal twoYear,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "ETFro 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDataSource source,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "ETFro 수집 지연") boolean delayed) {
}
