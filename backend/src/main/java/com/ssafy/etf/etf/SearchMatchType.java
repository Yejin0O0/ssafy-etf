package com.ssafy.etf.etf;

/**
 * 검색어가 ETF와 맞은 방식 (MVP-S02). 관련도순은 이 순서대로 줄 세운다. 자연어 검색(MVP-L10)이 들어오면 값만 늘린다(ADR 0002).
 */
public enum SearchMatchType {
	/** 종목명이나 종목코드가 검색어와 같다 */
	EXACT,
	/** 종목명이 검색어로 시작한다 */
	PREFIX,
	/** 종목명이나 종목코드가 검색어를 포함한다. 종목코드 앞부분 일치도 여기다 */
	CONTAINS
}
