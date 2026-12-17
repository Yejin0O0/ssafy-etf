package com.ssafy.etf.etf;

/**
 * 검색어와 맞은 ETF 하나. 목록 SQL은 이 종목코드로만 좁히고, 관련도순은 {@link #getRank()}로 줄 세운다.
 */
public class EtfSearchMatch {

	private final String ticker;
	private final SearchMatchType matchType;
	private final int rank;

	/** 종목 검색 결과. 관련도 단계는 맞은 방식 순서다 */
	public EtfSearchMatch(String ticker, SearchMatchType matchType) {
		this(ticker, matchType, matchType.ordinal());
	}

	/** 자연어 검색 결과처럼 관련도 순위를 직접 정한 결과 */
	public EtfSearchMatch(String ticker, SearchMatchType matchType, int rank) {
		this.ticker = ticker;
		this.matchType = matchType;
		this.rank = rank;
	}

	public String getTicker() {
		return ticker;
	}

	public SearchMatchType getMatchType() {
		return matchType;
	}

	/** 관련도 순위. 작을수록 앞이다. 종목 검색은 완전 일치 0 → 앞부분 일치 1 → 포함 2, 자연어 검색은 관련도순 자리다 */
	public int getRank() {
		return rank;
	}
}
