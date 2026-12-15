package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 위험 영역 (MVP-D05). 서비스가 KRX 종가로 산출한 값이라 영역 출처·지연 표시는 없고 계산 기준일만 담는다.
 * 위험 수준이 없으면 사유는 {@code missingReasons.riskLevel}에 있다(확인 중일 때만). 행이 없거나 상장폐지 ETF는 값이 모두 null이다.
 * 계산 기간은 σ 계산에 실제 쓴 가장 오래된·가장 최근 주간 종가의 날짜이고, 자산 분류 대체 기준과 계산하지 못한 경우는 null이다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record EtfDetailRisk(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "위험 수준, 1이 가장 위험") Integer riskLevel,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "산출 방식. 주간 수익률 156개 STANDARD, 52~155개 SHORT_HISTORY, 52개 미만 ASSET_CLASS",
		allowableValues = {"STANDARD", "SHORT_HISTORY", "ASSET_CLASS"}) String method,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "계산에 쓴 주간 수익률 개수") Integer weeksUsed,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "계산에 쓴 가장 오래된 주간 종가 날짜") LocalDate calcPeriodStart,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "계산에 쓴 가장 최근 주간 종가 날짜") LocalDate calcPeriodEnd,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "계산 기준일") LocalDate calcBaseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "추종 배수. 예: 1, 2, -1") BigDecimal yieldMultiple) {
// @formatter:on

	static EtfDetailRisk empty() {
		return new EtfDetailRisk(null, null, null, null, null, null, null);
	}
}
