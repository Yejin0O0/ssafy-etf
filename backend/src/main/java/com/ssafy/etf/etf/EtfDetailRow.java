package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ETF 상세 조회의 DB 행. 공개 테이블({@code etf}, {@code etf_current_price}, {@code etf_fee})만 읽는다.
 * <p>
 * MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param themes 테마 이름 JSON 배열 원문. 걸리지 않으면 {@code []}
 * @param changeRate 등락률(퍼센트)
 * @param priceBaseDate 그 ETF의 가격 기준일
 * @param stale 종가 미갱신
 * @param return1m 기간 수익률(퍼센트). 2y까지 같다
 * @param etfroAsOf ETFro 기준일
 * @param etfroLastSuccessDate ETFro 마지막 성공 수집일
 * @param holdingsAsOf 구성종목 기준일
 * @param distributionFrequency 분배 주기 코드. 정보 미확인이면 {@code null}
 * @param riskLevel 위험 수준. {@code etf_risk_level} 행이 없으면 이 줄의 위험 값은 모두 null
 * @param riskMissingReason 위험 수준을 비운 사유 원문
 * @param yieldMultiple 추종 배수
 * @param totalFee 총보수(퍼센트). ter·tradingCost도 같다. 보수 행이 없으면 넷 다 {@code null}이다
 * @param feeAsOf 보수 기준일
 */
record EtfDetailRow(String ticker, String name, String issuer, String indexNameKrx, String indexNameEtfro,
	String assetClass, String region, String themes, Boolean currencyHedged, LocalDate listedDate,
	String listingStatus, LocalDate delistedOn, Long closePrice, BigDecimal changeRate, Long netAssets,
	LocalDate priceBaseDate, Boolean stale, BigDecimal return1m, BigDecimal return3m, BigDecimal return1y,
	BigDecimal return2y, LocalDate etfroAsOf, LocalDate etfroLastSuccessDate, LocalDate holdingsAsOf,
	String distributionFrequency,
	Integer riskLevel, String riskMethod, Integer riskWeeksUsed, LocalDate riskCalcBaseDate, String riskMissingReason,
	BigDecimal yieldMultiple, BigDecimal totalFee, BigDecimal ter, BigDecimal tradingCost, LocalDate feeAsOf) {

	static final String DELISTED = "DELISTED";

	boolean delisted() {
		return DELISTED.equals(listingStatus);
	}
}
