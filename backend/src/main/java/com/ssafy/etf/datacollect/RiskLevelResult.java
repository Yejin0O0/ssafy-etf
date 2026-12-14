package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ssafy.etf.etf.MissingReason;

/**
 * ETF 하나의 위험 수준 계산 결과. {@code etf_risk_level_staging} 한 행이 된다(ERD 7절).
 *
 * @param riskLevel 1~6. 계산할 수 없으면 {@code null}
 * @param volatility 연환산 σ(넷째 자리 반올림). 자산 분류 대체 기준과 계산하지 못한 경우는 {@code null}
 * @param weeksUsed 주간 수익률 개수
 * @param periodStart 계산에 실제 쓴 가장 오래된 주간 종가의 날짜. σ로 계산한 경우만 있다
 * @param periodEnd 계산에 실제 쓴 가장 최근 주간 종가의 날짜. σ로 계산한 경우만 있다
 * @param missingReason 확인 중이면 {@code CHECKING}. 미확인은 {@code null}
 * @param knownUnavailable 상장 후 빈 주간 구간이나 미해결 가격 단위 조정 때문에 비웠다. 계산 작업이 실패해도 이전 값 대신 {@code null}로 둔다
 */
public record RiskLevelResult(String ticker, Integer riskLevel, BigDecimal volatility, RiskMethod method,
	Integer weeksUsed, LocalDate periodStart, LocalDate periodEnd, MissingReason missingReason,
	boolean knownUnavailable) {

	public boolean isKnownUnavailable() {
		return knownUnavailable;
	}

	/** 상장 후 빈 주간 구간: 미확인(risk-level.md 1-1) */
	static RiskLevelResult missingWeek(String ticker) {
		return new RiskLevelResult(ticker, null, null, null, null, null, null, null, true);
	}

	/** 미해결 가격 단위 조정: 확인 중(risk-level.md 1-1) */
	static RiskLevelResult adjustmentUnresolved(String ticker) {
		return new RiskLevelResult(ticker, null, null, null, null, null, null, MissingReason.CHECKING, true);
	}
}
