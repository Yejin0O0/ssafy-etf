package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

import tools.jackson.databind.json.JsonMapper;

/**
 * ETF 소식 조회를 실제 테이블로 확인한다 (UPD-01~05, Issue #349). 소식·기업·ETF는 모두 가짜 값이고, 다른 데이터와 겹치지 않게 먼 날짜를 쓴다.
 */
@DbTest
@Import({UpdateQueryService.class, UpdateQueryFlowTest.Config.class})
class UpdateQueryFlowTest {

	/** 한국 날짜 2097-01-10 */
	private static final Instant START = Instant.parse("2097-01-10T03:00:00Z");
	private static final LocalDate TODAY = LocalDate.of(2097, 1, 10);
	private static final String EXPLANATION = """
		{"summary":"가짜 요약이에요.","items":[{"sentence":"가짜 문장이에요.","evidence":"가짜 근거문장입니다."}],"terms":[]}""";

	@Autowired
	private UpdateQueryService service;
	@Autowired
	private DataSource dataSource;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		insertEtf("Q49001", "LISTED");
		insertEtf("Q49002", "LISTED");
		insertEtf("Q49003", "LISTED");
		insertEtf("Q49009", "DELISTED");
	}

	@Test
	@DisplayName("전체 소식은 오늘과 그 앞 6일 소식을 모두 주고 7일 전 소식은 없다")
	void marketIsRecentSevenDays() {
		long inside = insertBaseRate("2097-01-04", TODAY.minusDays(6), "EXPLAINED");
		long outside = insertBaseRate("2097-01-03", TODAY.minusDays(7), "EXPLAINED");
		long future = insertBaseRate("2097-01-11", TODAY.plusDays(1), "EXPLAINED");

		List<Long> ids = marketIds(service.getUpdates(null));

		assertThat(ids).contains(inside).doesNotContain(outside, future);
	}

	@Test
	@DisplayName("HIDDEN·COLLECTED·SKIPPED 소식은 어디에도 없고 상세는 404 UPDATE_NOT_FOUND다")
	void hiddenStatusesInvisible() {
		long hidden = insertBaseRate("2097-01-07", TODAY, "HIDDEN");
		long collected = insertBaseRate("2097-01-08", TODAY, "COLLECTED");
		long skipped = insertBaseRate("2097-01-09", TODAY, "SKIPPED");
		long fallback = insertBaseRate("2097-01-10", TODAY, "FALLBACK");

		UpdatesResponse response = service.getUpdates(null);

		assertThat(marketIds(response)).contains(fallback).doesNotContain(hidden, collected, skipped);
		for (long id : List.of(hidden, collected, skipped, 999_999_999L)) {
			assertThatThrownBy(() -> service.getUpdate(id, null)).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(UpdateErrorCode.UPDATE_NOT_FOUND));
		}
		assertThat(service.getUpdate(fallback, null).fallback()).isTrue();
	}

	@Test
	@DisplayName("정정된 공시는 목록에 최신 정정본만 있고, 원 공시 상세는 이어진 정정의 최신본 ID를 준다")
	void correctionChain() {
		long company = insertCompany("KR", "970010", null, "가짜회사");
		insertHolding("Q49001", 1, "970010", "코스피", "10");
		long original = insertDart("29970108000001", company, TODAY.minusDays(2), null, false, "EXPLAINED");
		long first = insertDart("29970109000001", company, TODAY.minusDays(1), original, true, "EXPLAINED");
		long second = insertDart("29970110000001", company, TODAY, first, true, "EXPLAINED");

		assertThat(marketIds(service.getUpdates(null))).contains(second).doesNotContain(original, first);
		UpdateDetailResponse detail = service.getUpdate(original, null);
		assertThat(detail.correctedBy()).isEqualTo(second);
		assertThat(service.getUpdate(second, null).correctedBy()).isNull();
		assertThat(service.getUpdate(second, null).isCorrection()).isTrue();
	}

	@Test
	@DisplayName("정정본이 모두 원 공시를 가리켜도(DART 수집 방식) 목록에는 가장 늦은 정정본만 있고, 앞 정정본 상세도 그것을 가리킨다")
	void siblingCorrections() {
		long company = insertCompany("KR", "970010", null, "가짜회사");
		insertHolding("Q49001", 1, "970010", "코스피", "10");
		long original = insertDart("29970108000001", company, TODAY.minusDays(2), null, false, "EXPLAINED");
		long first = insertDart("29970109000001", company, TODAY.minusDays(1), original, true, "EXPLAINED");
		long second = insertDart("29970110000001", company, TODAY, original, true, "EXPLAINED");
		long sameDay = insertDart("29970110000002", company, TODAY, original, true, "HIDDEN");

		assertThat(marketIds(service.getUpdates(null))).contains(second).doesNotContain(original, first, sameDay);
		assertThat(service.getUpdate(original, null).correctedBy()).isEqualTo(second);
		assertThat(service.getUpdate(first, null).correctedBy()).isEqualTo(second);
		assertThat(service.getUpdate(second, null).correctedBy()).isNull();
	}

	@Test
	@DisplayName("숨긴 정정본은 원 공시를 가리지 않는다")
	void hiddenCorrectionKeepsOriginal() {
		long company = insertCompany("KR", "970010", null, "가짜회사");
		insertHolding("Q49001", 1, "970010", "코스피", "10");
		long original = insertDart("29970108000001", company, TODAY.minusDays(2), null, false, "EXPLAINED");
		insertDart("29970109000001", company, TODAY.minusDays(1), original, true, "HIDDEN");

		assertThat(marketIds(service.getUpdates(null))).contains(original);
		assertThat(service.getUpdate(original, null).correctedBy()).isNull();
	}

	@Test
	@DisplayName("상세 응답에 근거문장 밖의 원문 발췌가 없다")
	void noSourceTextInDetail() {
		long id = insertBaseRate("2097-01-10", TODAY, "EXPLAINED");
		jdbc.update("INSERT INTO update_source_text (update_item_id, text, text_hash, created_at) VALUES (?, ?, ?, ?)",
			id, "가짜 근거문장입니다. 발췌에만있는가짜문장XYZ", "a".repeat(64), Timestamp.from(START));

		String detail = jsonMapper.writeValueAsString(service.getUpdate(id, null));
		String screen = jsonMapper.writeValueAsString(service.getUpdates(null));

		assertThat(detail).contains("가짜 근거문장입니다.").doesNotContain("발췌에만있는가짜문장XYZ");
		assertThat(screen).doesNotContain("발췌에만있는가짜문장XYZ");
	}

	@Test
	@DisplayName("기준 시각은 출처별 마지막 성공 수집 시각 중 가장 오래된 것이다")
	void asOfIsOldestSource() {
		upsertState("DART", "2097-01-10T01:00:00");
		upsertState("SEC", "2097-01-09T20:00:00");
		upsertState("BOK", "2097-01-10T02:00:00");
		upsertState("ETF", "2097-01-09T23:00:00");

		assertThat(service.getUpdates(null).asOf()).hasToString("2097-01-10T05:00+09:00");
	}

	@Test
	@DisplayName("한 번도 성공하지 않은 출처가 있으면 기준 시각을 정하지 않는다")
	void asOfNullUntilEverySourceSucceeds() {
		upsertState("DART", "2097-01-10T01:00:00");
		upsertState("SEC", "2097-01-09T20:00:00");
		upsertState("ETF", "2097-01-09T23:00:00");

		assertThat(service.getUpdates(null).asOf()).isNull();
	}

	@Test
	@DisplayName("본주와 우선주 비중을 더해 관심 ETF 묶음에 넣는다")
	void preferredShareAddsUp() {
		long member = insertMember("소식회원1");
		insertInterest(member, "Q49001");
		long company = insertCompany("KR", "970010", null, "가짜회사");
		insertHolding("Q49001", 1, "970010", "코스피", "3");
		insertHolding("Q49001", 2, "970015", "코스피", "2.5");
		long disclosure = insertDart("29970110000001", company, TODAY, null, false, "EXPLAINED");

		UpdateInterestResponse interest = service.getUpdates(member).interest();

		assertThat(interest.groups()).singleElement().satisfies(group -> assertThat(group.updates())
			.extracting(UpdateListItemResponse::id).containsExactly(disclosure));
	}

	@Test
	@DisplayName("같은 CIK의 두 티커를 담은 ETF는 담은 ETF 수에서 한 번만 세고, 상장폐지 ETF는 세지 않는다")
	void sameCikCountedOnce() {
		long classA = insertCompany("US", "QFAKE-A", "9999901", "Fake Holdings");
		insertCompany("US", "QFAKE-B", "9999901", "Fake Holdings");
		insertHolding("Q49001", 1, "QFAKE.A", "해외(뉴욕)", "3");
		insertHolding("Q49001", 2, "QFAKE.B", "해외(뉴욕)", "3");
		insertHolding("Q49002", 1, "QFAKE.B", "해외(뉴욕)", "6");
		insertHolding("Q49009", 1, "QFAKE.A", "해외(뉴욕)", "20");
		long filing = insertSec("0009999901-97-000001", classA, "9999901");

		UpdateListItemResponse item = service.getUpdates(null).market().stream()
			.filter(row -> row.update() != null && row.update().id() == filing).findFirst().orElseThrow().update();

		assertThat(item.relatedEtfInfo().holdingEtfCount()).isEqualTo(2);
		assertThat(item.title()).isEqualTo("Fake Holdings 실적 발표 (8-K)");
	}

	@Test
	@DisplayName("상장폐지된 관심 ETF는 폐지 소식으로만 나오고, 그 기업 공시는 상장 중인 관심 ETF로 잇는다")
	void delistedInterestEtf() {
		long member = insertMember("소식회원2");
		insertInterest(member, "Q49009");
		insertInterest(member, "Q49001");
		long company = insertCompany("KR", "970010", null, "가짜회사");
		insertHolding("Q49001", 1, "970010", "코스피", "6");
		insertHolding("Q49009", 1, "970010", "코스피", "30");
		long disclosure = insertDart("29970110000001", company, TODAY, null, false, "EXPLAINED");
		long delisting = insertEtfUpdate("DELISTING:Q49009:2097-01-09", "DELISTING", "Q49009", TODAY.minusDays(1));

		UpdatesResponse response = service.getUpdates(member);

		assertThat(response.interest().groups()).extracting(group -> group.etf().ticker())
			.containsExactlyInAnyOrder("Q49001", "Q49009");
		assertThat(response.interest().groups()).filteredOn(group -> group.etf().ticker().equals("Q49009"))
			.singleElement().satisfies(group -> assertThat(group.updates()).extracting(UpdateListItemResponse::id)
				.containsExactly(delisting));
		UpdateDetailResponse detail = service.getUpdate(disclosure, member);
		assertThat(detail.relatedEtfInfo().etf().ticker()).isEqualTo("Q49001");
		assertThat(detail.nextAction().etf().ticker()).isEqualTo("Q49001");
	}

	private List<Long> marketIds(UpdatesResponse response) {
		return response.market().stream().filter(row -> row.update() != null).map(row -> row.update().id()).toList();
	}

	private void insertEtf(String ticker, String listingStatus) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "가짜ETF" + ticker, listingStatus, now, now);
	}

	private void insertHolding(String etf, int rank, String code, String market, String weight) {
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, market, weight, is_cash_or_derivative) "
			+ "VALUES (?, ?, ?, ?, ?, ?, FALSE)", etf, rank, "가짜종목" + code, code, market,
			new java.math.BigDecimal(weight));
	}

	private long insertCompany(String market, String key, String cik, String name) {
		jdbc.update("INSERT INTO update_company (market, company_key, corp_code, cik, name, is_target, needs_backfill, "
			+ "synced_at) VALUES (?, ?, ?, ?, ?, TRUE, FALSE, ?)", market, key, "KR".equals(market) ? "99" + key : null,
			cik, name, Timestamp.from(START));
		return jdbc.queryForObject("SELECT id FROM update_company WHERE market = ? AND company_key = ?", Long.class,
			market, key);
	}

	private long insertItem(String source, String key, String type, String title, LocalDate date,
		LocalDateTime publishedAt, String url, String kind, Long companyId, String etfTicker, Long corrects,
		boolean correction, String status) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO update_item (source, source_key, update_type, title, published_date, published_at, "
			+ "source_url, target_kind, company_id, etf_ticker, corrects_item_id, is_correction, status, created_at, "
			+ "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", source, key, type, title, date,
			publishedAt, url, kind, companyId, etfTicker, corrects, correction, status, now, now);
		long id = jdbc.queryForObject("SELECT id FROM update_item WHERE source = ? AND source_key = ?", Long.class,
			source, key);
		if (!"FALLBACK".equals(status)) {
			jdbc.update("INSERT INTO update_explanation (update_item_id, content, generator, created_at) "
				+ "VALUES (?, ?, ?, ?)", id, EXPLANATION,
				"BOK".equals(source) || "ETF".equals(source) ? "TEMPLATE"
					: "LLM",
				now);
		}
		return id;
	}

	private long insertBaseRate(String key, LocalDate date, String status) {
		return insertItem("BOK", key, "BASE_RATE", "한국은행 기준금리 동결 (연 9.99%)", date, null,
			"https://example.invalid/bok", "MARKET", null, null, null, false, status);
	}

	private long insertDart(String receiptNo, long companyId, LocalDate date, Long corrects, boolean correction,
		String status) {
		return insertItem("DART", receiptNo, "EARNINGS", (correction ? "[기재정정]" : "") + "영업(잠정)실적(공정공시)",
			date, null, "https://dart.fss.or.kr/dsaf001/main.do?rcpNo=" + receiptNo, "COMPANY", companyId, null,
			corrects, correction, status);
	}

	private long insertSec(String accession, long companyId, String cik) {
		return insertItem("SEC", accession, "SEC_EARNINGS", "8-K 2.02, 9.01", TODAY,
			LocalDateTime.of(2097, 1, 10, 0, 0), "https://www.sec.gov/Archives/edgar/data/" + cik + "/x/"
				+ accession + "-index.htm",
			"COMPANY", companyId, null, null, false, "EXPLAINED");
	}

	private long insertEtfUpdate(String key, String type, String ticker, LocalDate date) {
		return insertItem("ETF", key, type, "가짜ETF" + ticker + " 변화", date, null, "/etfs/" + ticker, "ETF", null,
			ticker, null, false, "EXPLAINED");
	}

	private void upsertState(String source, String lastSuccessAtUtc) {
		jdbc.update("INSERT INTO update_source_state (source, last_success_at, last_success_date) VALUES (?, ?, ?) "
			+ "ON DUPLICATE KEY UPDATE last_success_at = VALUES(last_success_at)", source,
			LocalDateTime.parse(lastSuccessAtUtc), TODAY);
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertInterest(long memberId, String ticker) {
		jdbc.update("INSERT INTO interest_etf (member_id, etf_ticker, created_at) VALUES (?, ?, ?)", memberId, ticker,
			Timestamp.from(START));
	}

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}

		@Bean
		JsonMapper jsonMapper() {
			return JsonMapper.builder().build();
		}
	}
}
