package com.ssafy.etf.etf;

import java.math.BigDecimal;

/**
 * 비교 후보 ETF를 찾을 기준 ETF의 DB 행 ({@code etf}). MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param yieldMultiple 추종 배수. 미확인이면 {@code null}
 */
record CompareBaseRow(String ticker, String listingStatus, BigDecimal yieldMultiple, String indexNameKrx,
	String indexNameEtfro) {

	boolean delisted() {
		return EtfDetailRow.DELISTED.equals(listingStatus);
	}
}
