package com.ssafy.etf.datacollect;

import java.math.BigDecimal;

/**
 * 자산 분류 대체 기준(risk-level.md 1-4)에 쓰는 ETF 분류 값. {@code null}은 미확인이다(classification.md 결측 처리).
 *
 * @param yieldMultiple 추종 배수
 * @param shortTermCash 단기 자금용 여부
 * @param hasTheme 테마가 1개 이상 있는지. 테마 값이 없으면 {@code null}
 */
public record RiskClassification(BigDecimal yieldMultiple, Boolean shortTermCash, AssetClass assetClass,
	Boolean hasTheme) {
}
