package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 비용 영역 (MVP-D04·D07). 출처는 ETFro {@code etf_fee}이고 비율은 소수다.
 * 세 값은 정의가 달라 더하지 않는다. 기준일은 보수 기준일이고, {@code delayed}는 그 종목의 ETFro 마지막 성공 수집일로 판단한다.
 * 상장폐지 ETF는 값과 기준일이 모두 null이다.
 */
public record EtfDetailFees(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "총보수") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "합성총보수(TER)")
	BigDecimal ter,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "거래비용")
	BigDecimal tradingCost,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "보수 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDataSource source,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "ETFro 수집 지연") boolean delayed) {
}
