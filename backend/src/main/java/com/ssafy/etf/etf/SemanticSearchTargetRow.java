package com.ssafy.etf.etf;

import java.math.BigDecimal;

/**
 * 자연어 검색으로 좁힐 상장 ETF의 DB 행. MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param themes 테마 이름 JSON 배열 원문
 */
public record SemanticSearchTargetRow(String ticker, String assetClass, String region, String themes,
	Integer riskLevel, BigDecimal yieldMultiple, Boolean currencyHedged, String issuer, BigDecimal totalFee,
	BigDecimal distributionRate, Long netAssets) {
}
