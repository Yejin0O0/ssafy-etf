package com.ssafy.etf.updates;

/**
 * SEC EDGAR를 한 번 부르고 응답 본문을 그대로 돌려준다. 해석은 {@link SecResponses}, 재시도와 호출 간격은 {@link UpdateCaller}가 맡는다.
 * HTTP 호출 실패는 {@link UpdateCallException}으로 던진다. User-Agent에는 {@code SEC_USER_AGENT}(이름과 연락처)를 넣는다.
 */
public interface SecClient {

	/** 티커–CIK 목록({@code company_tickers.json}) */
	String companyTickers();

	/** 기업 공시 목록({@code submissions/CIK##########.json}) */
	String submissions(String cik);

	/** 공시 폴더의 파일({@code Archives/edgar/data/{cik}/{접수번호 숫자}/{파일}}) */
	String archive(String cik, String accessionNumber, String fileName);
}
