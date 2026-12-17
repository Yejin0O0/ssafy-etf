package com.ssafy.etf.etf;

/** 자연어 검색어가 ETF를 찾는 뜻인지 (MVP-L10 보충 해석 조건). */
public enum SearchIntent {
	/** ETF를 찾는 검색이다 */
	ETF_SEARCH,
	/** "ETF가 뭐야?", "오늘 사도 돼?"처럼 ETF를 찾는 뜻이 아니다. 검색어가 없을 때와 같은 목록을 돌려준다 */
	OTHER
}
