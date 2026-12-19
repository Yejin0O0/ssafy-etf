package com.ssafy.etf.updates;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 출처의 기업 목록. 국내는 DART 고유번호 목록, 미국은 SEC 티커–CIK 목록이다.
 */
@Component
public class SourceUpdateCompanyDirectory implements UpdateCompanyDirectory {

	private final DartClient dartClient;
	private final SecClient secClient;
	private final UpdateCaller dartCaller;
	private final UpdateCaller secCaller;

	public SourceUpdateCompanyDirectory(DartClient dartClient, SecClient secClient,
		@Qualifier(UpdateConfig.DART_CALLER)
		UpdateCaller dartCaller,
		@Qualifier(UpdateConfig.SEC_CALLER)
		UpdateCaller secCaller) {
		this.dartClient = dartClient;
		this.secClient = secClient;
		this.dartCaller = dartCaller;
		this.secCaller = secCaller;
	}

	@Override
	public List<UpdateCompanyEntry> fetch(CompanyMarket market) {
		return switch (market) {
			case KR -> dartCaller.call("corpCode", () -> DartResponses.parseCorpCodes(dartClient.corpCodes()));
			case US -> secCaller.call("company_tickers",
				() -> SecResponses.parseCompanyTickers(secClient.companyTickers()));
		};
	}
}
