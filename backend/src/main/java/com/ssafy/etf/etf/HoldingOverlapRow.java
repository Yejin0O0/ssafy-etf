package com.ssafy.etf.etf;

import java.math.BigDecimal;

/**
 * 대상 ETF의 주요 종목 중 기준 ETF의 주요 종목과 code가 같은 종목 한 행. 대상 ETF 정보가 행마다 반복된다.
 * MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param totalFee 총보수(퍼센트)
 */
record HoldingOverlapRow(String ticker, String name, String code, BigDecimal totalFee, Long netAssets) {
}
