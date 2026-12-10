package com.ssafy.etf.etf;

/**
 * 검색어와 맞은 ETF 하나. 목록 SQL은 이 종목코드로만 좁히고, 관련도순은 {@link #getRank()}로 줄 세운다.
 */
public class EtfSearchMatch {

	private final String ticker;
	private final SearchMatchType matchType;

	public EtfSearchMatch(String ticker, SearchMatchType matchType) {
		this.ticker = ticker;
		this.matchType = matchType;
	}

	public String getTicker() {
		return ticker;
	}

	public SearchMatchType getMatchType() {
		return matchType;
	}

	/** 관련도 단계. 완전 일치 0 → 앞부분 일치 1 → 포함 2 ({@link SearchMatchType} 선언 순서) */
	public int getRank() {
		return matchType.ordinal();
	}
}
