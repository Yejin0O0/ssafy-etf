package com.ssafy.etf.updates;

/**
 * 기업 연결표 한 행({@code update_company}, ERD 9절).
 *
 * @param corpCode DART 고유번호. 미국 기업은 {@code null}
 * @param cik SEC CIK. 국내 기업은 {@code null}
 */
public record UpdateCompany(long id, CompanyMarket market, String companyKey, String corpCode, String cik,
	String name, boolean isTarget, boolean needsBackfill) {
}
