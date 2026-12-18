package com.ssafy.etf.updates;

/**
 * 출처 목록(DART 고유번호 목록, SEC 티커–CIK 목록)에서 읽은 기업 하나. 기업 연결표에 upsert한다.
 */
public record UpdateCompanyEntry(CompanyMarket market, String companyKey, String corpCode, String cik,
	String name) {
}
