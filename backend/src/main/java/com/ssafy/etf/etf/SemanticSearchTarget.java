package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.List;

/**
 * 자연어 검색으로 좁힐 상장 ETF 한 행 (MVP-L10). {@code null}은 값이 비어 있다(미확인 포함).
 *
 * @param themes 테마 이름. 읽을 수 없으면 {@code null}
 * @param riskLevel 위험 수준(1~6, 1이 가장 위험하다)
 * @param totalFee 총보수(퍼센트)
 * @param distributionRate 최근 12개월 분배율(퍼센트)
 */
public record SemanticSearchTarget(String ticker, String assetClass, String region, List<String> themes,
	Integer riskLevel, BigDecimal yieldMultiple, Boolean currencyHedged, String issuer, BigDecimal totalFee,
	BigDecimal distributionRate, Long netAssets) {
}
