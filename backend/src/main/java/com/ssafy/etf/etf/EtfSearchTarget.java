package com.ssafy.etf.etf;

/** 검색어와 비교할 상장 ETF의 종목코드와 종목명. */
public class EtfSearchTarget {

	private String ticker;
	private String name;

	public String getTicker() {
		return ticker;
	}

	public void setTicker(String ticker) {
		this.ticker = ticker;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}
}
