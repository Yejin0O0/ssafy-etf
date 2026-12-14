package com.ssafy.etf.etf;

import java.math.BigDecimal;

/**
 * 상세 구성종목의 DB 행 ({@code etf_holding}). MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param weight 구성 비중(퍼센트)
 */
record EtfDetailHoldingRow(int holdingRank, String nameKo, String name, BigDecimal weight,
	boolean cashOrDerivative) {
}
