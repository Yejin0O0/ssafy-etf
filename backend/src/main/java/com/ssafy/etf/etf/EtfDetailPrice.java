package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 가격 영역 (MVP-D02·D07). 비율은 소수, 금액은 원 단위다.
 * 상장폐지 ETF는 마지막 종가와 그 날짜만 담는다. 종가 미갱신이면 등락률은 null이다.
 * 순자산총액은 KRX 공시값이다. {@code delayed}는 공개 기준일이 기대 기준일보다 1거래일 이상 늦은지다.
 */
public record EtfDetailPrice(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "종가, 원") Long closePrice,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "등락률") BigDecimal changeRate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "순자산총액, 원") Long netAssets,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "종가 미갱신") boolean stale,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "가격 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDataSource source,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "가격 지연") boolean delayed) {
}
