package com.ssafy.etf.updates;

import java.math.BigDecimal;

/**
 * 소식 조회의 비중 계산에 쓰는 공개된 구성종목 한 행. 상장 중인 ETF의 현금·파생이 아닌 행만 읽는다.
 *
 * @param weight 퍼센트. 비어 있으면(미확인) {@code null}
 */
public record UpdateHoldingWeightRow(String etfTicker, String etfName, String code, String market,
	BigDecimal weight) {
}
