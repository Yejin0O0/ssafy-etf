package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ETFro 종목 응답에서 읽은 기본 속성과 분류 원본(field-mapping.md ETFro 절). 없는 값은 {@code null}이다. 비율은 원본 퍼센트 값 그대로다.
 *
 * @param isin ISIN({@code isin})
 * @param issuer 운용사({@code provider})
 * @param listedDate 상장일({@code listed_date})
 * @param indexName ETFro 지수명({@code index_name})
 * @param asOf ETFro 기준일({@code as_of})
 * @param assetPath {@code classification.asset_path}
 * @param marketPath {@code classification.market_path}
 * @param themeCode {@code classification.theme_code}
 * @param yieldMultiple 추종 배수({@code classification.yield_multiple})
 * @param return1m 1개월 수익률(퍼센트, {@code returns_pct.1M})
 * @param return3m 3개월 수익률(퍼센트, {@code returns_pct.3M})
 * @param return1y 1년 수익률(퍼센트, {@code returns_pct.1Y})
 * @param return2y 2년 수익률(퍼센트, {@code returns_pct.2Y})
 * @param ttmPayCount 최근 12개월 지급 횟수({@code distributions.ttm_pay_count})
 * @param holdingsCount 운용사가 밝힌 전체 구성종목 수({@code holdings.count})
 * @param holdingsDisclosurePolicy 구성 공개 범위 원본 문자열({@code holdings.disclosure.policy})
 * @param distributionRate 최근 12개월 분배율(퍼센트, {@code distributions.ttm_distribute_rt_pct})
 */
public record EtfroProduct(String isin, String issuer, LocalDate listedDate, String indexName, LocalDate asOf,
	String assetPath, String marketPath, String themeCode, BigDecimal yieldMultiple, BigDecimal return1m,
	BigDecimal return3m, BigDecimal return1y, BigDecimal return2y, Integer ttmPayCount, Integer holdingsCount,
	String holdingsDisclosurePolicy, BigDecimal distributionRate) {
}
