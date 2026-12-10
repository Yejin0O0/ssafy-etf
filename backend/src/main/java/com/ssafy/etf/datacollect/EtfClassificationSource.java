package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * 분류 계산에 쓰는 원본값. 없는 값은 {@code null}로 받는다(빈 문자열도 없는 값으로 본다).
 *
 * @param name 상품명(KRX {@code ISU_NM}). 배치 검증상 항상 있다
 * @param indexName 기초지수명. 없을 수 있다
 * @param assetPath ETFro {@code classification.asset_path} (예: {@code 주식 > 시장대표 > 시장대표})
 * @param marketPath ETFro {@code classification.market_path} (예: {@code 해외 > 북미 > 미국})
 * @param themeCode ETFro {@code classification.theme_code} (예: {@code 0101999})
 * @param yieldMultiple ETFro {@code classification.yield_multiple}. 숫자가 아니면 호출하는 쪽이 {@code null}로 넘긴다
 */
public record EtfClassificationSource(String name, String indexName, String assetPath, String marketPath,
	String themeCode, BigDecimal yieldMultiple) {

	public EtfClassificationSource {
		Objects.requireNonNull(name, "상품명은 배치 검증상 항상 있어야 한다");
	}
}
