package com.ssafy.etf.datacollect;

/**
 * 위험 수준 산출 방식 ({@code etf_risk_level.method}, ERD 7절, risk-level.md 1-4).
 */
public enum RiskMethod {
	/** 주간 수익률 156개로 계산 */
	STANDARD,
	/** 52~155개로 계산한 대체 기준 */
	SHORT_HISTORY,
	/** 52개 미만이라 자산 분류 표로 정한 대체 기준 */
	ASSET_CLASS
}
