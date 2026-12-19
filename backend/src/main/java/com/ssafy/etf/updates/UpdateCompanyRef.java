package com.ssafy.etf.updates;

/**
 * 기업 연결표의 키. 국내는 본주 종목코드, 미국은 '.'을 '-'로 바꾼 티커다(ERD 9절).
 */
public record UpdateCompanyRef(CompanyMarket market, String companyKey) {
}
