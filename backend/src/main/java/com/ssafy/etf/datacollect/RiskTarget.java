package com.ssafy.etf.datacollect;

import java.time.LocalDate;

/**
 * 위험 수준을 계산할 ETF 하나 (준비 테이블의 상장 종목).
 *
 * @param listedDate 상장일. 없으면 {@code null}이고 risk-level.md 1-1의 판정을 따른다
 * @param classification 분류 값. ETFro 분류를 아직 받지 못해 분류 칼럼이 모두 비었으면 {@code null}이다
 */
public record RiskTarget(String ticker, LocalDate listedDate, RiskClassification classification) {
}
