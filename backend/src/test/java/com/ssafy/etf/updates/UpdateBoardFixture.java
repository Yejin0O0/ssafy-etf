package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.json.JsonMapper;

/**
 * {@link UpdateBoard} 테스트용 소식·구성종목·기업 연결표. 값은 모두 가짜다.
 */
final class UpdateBoardFixture {

	static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
	static final String EXPLANATION = """
		{"summary":"가짜 한줄요약이에요.","items":[{"sentence":"가짜 문장이에요.","evidence":"가짜 근거문장."}],"terms":[]}""";

	final List<UpdateHoldingWeightRow> holdings = new ArrayList<>();
	final List<UpdateCompany> companies = new ArrayList<>();
	private long companyId = 1;

	/** 국내 기업. 키는 본주 종목코드다 */
	UpdateCompany krCompany(String key, String name) {
		UpdateCompany company = new UpdateCompany(companyId++, CompanyMarket.KR, key, "0000000" + companyId, null,
			name, true, false);
		companies.add(company);
		return company;
	}

	UpdateCompany usCompany(String ticker, String cik, String name) {
		UpdateCompany company = new UpdateCompany(companyId++, CompanyMarket.US, ticker, null, cik, name, true,
			false);
		companies.add(company);
		return company;
	}

	/** 상장 중인 ETF의 구성종목 한 행(퍼센트) */
	UpdateBoardFixture hold(String etf, String code, String market, String weight) {
		holdings.add(new UpdateHoldingWeightRow(etf, "가짜ETF" + etf, code, market, new BigDecimal(weight)));
		return this;
	}

	UpdateBoardFixture holdKr(String etf, String code, String weight) {
		return hold(etf, code, "코스피", weight);
	}

	UpdateBoard board(List<UpdateInterestEtfRow> interestEtfs) {
		return board(TODAY, interestEtfs);
	}

	UpdateBoard board(LocalDate today, List<UpdateInterestEtfRow> interestEtfs) {
		return new UpdateBoard(today, UpdateHoldingIndex.of(holdings, companies), interestEtfs,
			new UpdateExplanationReader(JsonMapper.builder().build()));
	}

	static UpdateInterestEtfRow interest(String ticker) {
		return new UpdateInterestEtfRow(ticker, "가짜ETF" + ticker, true);
	}

	static UpdateInterestEtfRow delistedInterest(String ticker) {
		return new UpdateInterestEtfRow(ticker, "가짜ETF" + ticker, false);
	}

	static UpdateViewRow dart(long id, UpdateCompany company, LocalDate date) {
		return new UpdateViewRow(id, UpdateSource.DART, UpdateType.EARNINGS, "영업(잠정)실적(공정공시)", date, null,
			"https://dart.fss.or.kr/dsaf001/main.do?rcpNo=2026" + id, UpdateTargetKind.COMPANY, company.id(),
			company.name(), company.market(), company.companyKey(), company.cik(), null, null, null, null, false,
			UpdateStatus.EXPLAINED, EXPLANATION, "LLM", false);
	}

	static UpdateViewRow sec(long id, UpdateCompany company, String filedCik, String title, LocalDate date,
		LocalDateTime acceptedAtUtc) {
		return new UpdateViewRow(id, UpdateSource.SEC, UpdateType.SEC_EARNINGS, title, date, acceptedAtUtc,
			"https://www.sec.gov/Archives/edgar/data/" + filedCik
				+ "/000000000026000001/0000000000-26-000001-index.htm",
			UpdateTargetKind.COMPANY, company.id(), company.name(), company.market(), company.companyKey(),
			company.cik(), null, null, null, null, title.startsWith("8-K/A"), UpdateStatus.EXPLAINED, EXPLANATION,
			"LLM", false);
	}

	static UpdateViewRow etf(long id, UpdateType type, String ticker, LocalDate date) {
		return new UpdateViewRow(id, UpdateSource.ETF, type, "가짜ETF" + ticker + " 변화", date, null,
			"/etfs/" + ticker, UpdateTargetKind.ETF, null, null, null, null, null, ticker, "가짜ETF" + ticker,
			type != UpdateType.DELISTING, null, false, UpdateStatus.EXPLAINED, EXPLANATION, "TEMPLATE", false);
	}

	static UpdateViewRow baseRate(long id, LocalDate date) {
		return new UpdateViewRow(id, UpdateSource.BOK, UpdateType.BASE_RATE, "한국은행 기준금리 동결 (연 9.99%)", date,
			null, "https://example.invalid/bok", UpdateTargetKind.MARKET, null, null, null, null, null, null, null,
			null, null, false, UpdateStatus.EXPLAINED, EXPLANATION, "TEMPLATE", false);
	}

	static UpdateViewRow superseded(UpdateViewRow row) {
		return new UpdateViewRow(row.id(), row.source(), row.updateType(), row.title(), row.publishedDate(),
			row.publishedAt(), row.sourceUrl(), row.targetKind(), row.companyId(), row.companyName(),
			row.companyMarket(), row.companyKey(), row.companyCik(), row.etfTicker(), row.etfName(), row.etfListed(),
			row.correctsItemId(), row.isCorrection(), row.status(), row.explanationContent(), row.generator(), true);
	}

	static UpdateViewRow fallback(UpdateViewRow row) {
		return new UpdateViewRow(row.id(), row.source(), row.updateType(), row.title(), row.publishedDate(),
			row.publishedAt(), row.sourceUrl(), row.targetKind(), row.companyId(), row.companyName(),
			row.companyMarket(), row.companyKey(), row.companyCik(), row.etfTicker(), row.etfName(), row.etfListed(),
			row.correctsItemId(), row.isCorrection(), UpdateStatus.FALLBACK, null, null, row.superseded());
	}

	static LocalDate daysAgo(int days) {
		return TODAY.minusDays(days);
	}
}
