package com.ssafy.etf.datacollect;

import java.math.BigDecimal;

/**
 * 검증을 통과한 KRX 일별 시세 한 행 (field-mapping.md KRX 절). 결측은 {@code null}이고 0은 0이다. 비율은 원본 퍼센트 값 그대로다.
 *
 * @param ticker 종목코드({@code ISU_CD}). 문자열 그대로다
 * @param name 종목명({@code ISU_NM})
 * @param indexName KRX 기초지수명({@code IDX_IND_NM})
 * @param nav 0 이하·결측이면 {@code null}이다
 */
public record KrxPriceRow(String ticker, String name, String indexName, long closePrice, Long changePrice,
	BigDecimal changeRate, Long openPrice, Long highPrice, Long lowPrice, Long volume, Long tradeValue, Long marketCap,
	Long netAssets, BigDecimal nav, Long listedShares) {
}
