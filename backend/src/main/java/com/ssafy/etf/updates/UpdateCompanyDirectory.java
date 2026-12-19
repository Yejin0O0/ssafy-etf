package com.ssafy.etf.updates;

import java.util.List;

/**
 * 출처의 기업 목록을 받는다. 국내는 DART {@code corpCode.xml}, 미국은 SEC {@code company_tickers.json}이다.
 * 호출 실패는 {@link UpdateCallException}으로 던진다.
 */
public interface UpdateCompanyDirectory {

	List<UpdateCompanyEntry> fetch(CompanyMarket market);
}
