package com.ssafy.etf.etf;

/** 기준 ETF의 주요 종목 한 행 ({@code etf_holding}). SQL의 SELECT 순서와 같게 둔다 */
record CompareTopHoldingRow(String code, String nameKo, String name) {

	String displayName() {
		return nameKo != null ? nameKo : name;
	}
}
