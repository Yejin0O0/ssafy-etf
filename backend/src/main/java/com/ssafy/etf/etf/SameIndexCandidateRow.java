package com.ssafy.etf.etf;

import java.math.BigDecimal;

/**
 * 같은 지수 ETF의 DB 행. MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param totalFee 총보수(퍼센트)
 */
record SameIndexCandidateRow(String ticker, String name, String indexName, BigDecimal totalFee, Long netAssets,
	BigDecimal yieldMultiple) {
}
