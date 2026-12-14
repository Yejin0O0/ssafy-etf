package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

import tools.jackson.databind.JsonNode;

/**
 * ETFro 종목 응답 하나를 준비 테이블과 상위 10종목 스냅샷에 저장한다 (Issue #216, MVP-D03·D04·D06). 종목코드·이름·응답은 가짜 값이다.
 * 상위 10종목 스냅샷은 지금 V5의 {@code etf} FK가 있어도 돌도록 공개 테이블 {@code etf}에도 같은 종목을 넣는다(etf-data/04가 FK를 없앤다).
 */
@DbTest
@ExtendWith(OutputCaptureExtension.class)
@Import({EtfroProductStore.class, EtfBaseAttributeService.class, EtfroProductStoreTest.Config.class})
class EtfroProductStoreTest {

	private static final Instant NOW = Instant.parse("2026-12-11T23:30:00Z");
	private static final LocalDate TARGET_DATE = LocalDate.of(2026, 12, 11);
	private static final LocalDate PREVIOUS_DATE = LocalDate.of(2026, 12, 10);
	private static final String TICKER = "900001";
	private static final String OTHER_TICKER = "900002";

	private static final String RESPONSE = """
		{"code": "900001", "as_of": 20261211, "provider": "가짜운용",
			"fees_pct": {"ter": 0.5, "ter_excluding_other_costs": 0.45, "trading_cost": 0.1,
				"components": {"운용보수": 0.3}},
			"holdings": {"as_of": 20261210,
				"items": [{"rank": 1, "name": "가짜전자", "code": "900100", "weight_pct": 60},
					{"rank": 2, "name": "가짜화학", "code": "900200", "weight_pct": 40}],
				"top": [{"rank": 1, "name": "가짜전자", "code": "900100", "weight_pct": 60},
					{"rank": 2, "name": "가짜화학", "code": "900200", "weight_pct": 40}]},
			"distributions": {"recent": [{"payment_ymd": "20261130", "actual_ymd": "20261202", "distribution": 120}]}}
		""";

	@Autowired
	private EtfroProductStore store;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private BatchFailedItemMapper failedItemMapper;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		insertStagingEtf(TICKER);
		insertStagingEtf(OTHER_TICKER);
	}

	@Test
	@DisplayName("저장하면 보수·전체 구성종목·분배금이 준비 테이블에 들어가고 기본 속성·성공일·구성 기준일이 함께 기록된다")
	void storesProductInfoInStaging() {
		save(TICKER, RESPONSE);

		Map<String, Object> fee = jdbc.queryForMap("SELECT * FROM etf_fee_staging WHERE ticker = ?", TICKER);
		assertThat((BigDecimal)fee.get("total_fee")).isEqualByComparingTo("0.45");
		assertThat((BigDecimal)fee.get("ter")).isEqualByComparingTo("0.5");
		assertThat((BigDecimal)fee.get("trading_cost")).isEqualByComparingTo("0.1");
		assertThat((String)fee.get("components")).contains("운용보수");
		assertThat(fee.get("as_of")).isEqualTo(Date.valueOf(TARGET_DATE));
		assertThat(jdbc.queryForList("SELECT name FROM etf_holding_staging WHERE ticker = ? ORDER BY holding_rank",
			String.class, TICKER)).containsExactly("가짜전자", "가짜화학");
		assertThat(jdbc.queryForObject(
			"SELECT amount_per_share FROM etf_distribution_staging WHERE ticker = ? AND record_date = '2026-11-30'",
			BigDecimal.class, TICKER)).isEqualByComparingTo("120");
		Map<String, Object> etf = jdbc.queryForMap("SELECT * FROM etf_staging WHERE ticker = ?", TICKER);
		assertThat(etf).containsEntry("etfro_last_success_date", Date.valueOf(TARGET_DATE))
			.containsEntry("holdings_as_of", Date.valueOf(PREVIOUS_DATE))
			.containsEntry("issuer", "가짜운용");
	}

	@Test
	@DisplayName("보수·전체 구성종목·분배금은 준비 테이블에만 쓰이고 공개 테이블은 바뀌지 않는다")
	void leavesPublishedTablesUntouched() {
		insertPublishedEtf(TICKER);
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES (?, 0.99)", TICKER);
		jdbc.update(
			"INSERT INTO etf_holding (ticker, holding_rank, name, is_cash_or_derivative) VALUES (?, 1, '공개본', false)",
			TICKER);

		save(TICKER, RESPONSE);

		assertThat(jdbc.queryForObject("SELECT total_fee FROM etf_fee WHERE ticker = ?", BigDecimal.class, TICKER))
			.isEqualByComparingTo("0.99");
		assertThat(jdbc.queryForList("SELECT name FROM etf_holding WHERE ticker = ?", String.class, TICKER))
			.containsExactly("공개본");
		assertThat(count("etf_distribution", TICKER)).isZero();
		assertThat(jdbc.queryForObject("SELECT etfro_last_success_date FROM etf WHERE ticker = ?", Date.class, TICKER))
			.isNull();
	}

	@Test
	@DisplayName("구성종목이 빈 배열이거나 필드가 없으면 그 종목의 준비 테이블 구성종목이 0행이 되고 성공일은 기록된다")
	void replacesHoldingsWithNothingWhenEmptyOrMissing() {
		save(TICKER, RESPONSE);
		save(OTHER_TICKER, RESPONSE.replace("900001", OTHER_TICKER));

		save(TICKER, "{\"code\": \"900001\", \"as_of\": 20261211, \"holdings\": {\"items\": [], \"top\": []}}");
		save(OTHER_TICKER, "{\"code\": \"900002\", \"as_of\": 20261211}");

		assertThat(count("etf_holding_staging", TICKER)).isZero();
		assertThat(count("etf_holding_staging", OTHER_TICKER)).isZero();
		assertThat(jdbc.queryForObject("SELECT etfro_last_success_date FROM etf_staging WHERE ticker = ?", Date.class,
			OTHER_TICKER)).isEqualTo(Date.valueOf(TARGET_DATE));
	}

	@Test
	@DisplayName("저장하면 그 종목의 그 목표 거래일 ETFro 실패 행이 같은 트랜잭션에서 지워지고 다른 날·다른 종목의 행은 남는다")
	void clearsFailedItemOfSavedTickerInSameTransaction() {
		insertFailed(TICKER, TARGET_DATE);
		insertFailed(TICKER, PREVIOUS_DATE);
		insertFailed(OTHER_TICKER, TARGET_DATE);

		save(TICKER, RESPONSE);

		assertThat(failedTickers(TARGET_DATE)).containsExactly(OTHER_TICKER);
		assertThat(failedTickers(PREVIOUS_DATE)).containsExactly(TICKER);
	}

	@Test
	@DisplayName("한 종목을 저장해도 다른 종목의 준비 테이블 데이터는 그대로 남는다")
	void keepsOtherTickersLastData() {
		save(OTHER_TICKER, RESPONSE.replace("900001", OTHER_TICKER));
		jdbc.update("UPDATE etf_staging SET etfro_last_success_date = ? WHERE ticker = ?", PREVIOUS_DATE, OTHER_TICKER);

		save(TICKER, RESPONSE);

		assertThat(count("etf_holding_staging", OTHER_TICKER)).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT etfro_last_success_date FROM etf_staging WHERE ticker = ?", Date.class,
			OTHER_TICKER)).isEqualTo(Date.valueOf(PREVIOUS_DATE));
	}

	@Test
	@DisplayName("공개 etf 행이 없는 종목도 상위 10종목을 (종목, 목표 거래일)로 쌓고, 같은 날을 다시 저장하면 그날 행만 바꾼다")
	void stacksTopHoldingSnapshotByTargetDate() {
		jdbc.update(
			"INSERT INTO etf_holding_top10_snapshot (ticker, base_date, holding_rank, name) VALUES (?, ?, 1, '전날')",
			TICKER, PREVIOUS_DATE);
		jdbc.update(
			"INSERT INTO etf_holding_top10_snapshot (ticker, base_date, holding_rank, name) VALUES (?, ?, 3, '지난 값')",
			TICKER, TARGET_DATE);

		save(TICKER, RESPONSE);

		assertThat(jdbc.queryForList("SELECT name FROM etf_holding_top10_snapshot WHERE ticker = ? AND base_date = ? "
			+ "ORDER BY holding_rank", String.class, TICKER, TARGET_DATE)).containsExactly("가짜전자", "가짜화학");
		assertThat(jdbc.queryForList("SELECT name FROM etf_holding_top10_snapshot WHERE ticker = ? AND base_date = ?",
			String.class, TICKER, PREVIOUS_DATE)).containsExactly("전날");
	}

	@Test
	@DisplayName("순위 없는 구성종목 행은 전체 구성종목 뒤에 현금·파생 행으로 들어가고 스냅샷에는 들어가지 않는다")
	void storesUnrankedHoldingsAsCashOrDerivative() {
		save(TICKER,
			"""
				{"code": "900001", "as_of": 20261211, "holdings": {
					"items": [{"rank": null, "name": "가짜 파생", "code": "900300"},
						{"rank": 1, "name": "가짜전자", "code": "900100"}],
					"top": [{"rank": null, "name": "가짜 파생"}, {"rank": 1, "name": "가짜전자"}]}}
				""");

		assertThat(jdbc.queryForList("SELECT holding_rank, name, is_cash_or_derivative FROM etf_holding_staging "
			+ "WHERE ticker = ? ORDER BY holding_rank", TICKER)).extracting(row -> row.get("name"),
				row -> row.get("is_cash_or_derivative"))
			.containsExactly(tuple("가짜전자", false), tuple("가짜 파생", true));
		assertThat(jdbc.queryForList("SELECT name FROM etf_holding_top10_snapshot WHERE ticker = ?", String.class,
			TICKER)).containsExactly("가짜전자");
	}

	@Test
	@DisplayName("상위 10종목 비중 합계가 100%를 넘어도 저장하고 경고 로그만 남긴다. 로그에 비중 값은 없다")
	void storesTopHoldingsOverHundredPercentWithWarning(CapturedOutput output) {
		save(TICKER, """
			{"code": "900001", "as_of": 20261211, "holdings": {"top": [
				{"rank": 1, "name": "가짜전자", "weight_pct": 70.5}, {"rank": 2, "name": "가짜화학", "weight_pct": 40.25}]}}
			""");

		assertThat(count("etf_holding_top10_snapshot", TICKER)).isEqualTo(2);
		assertThat(output).contains("상위 10종목 비중 합계가 100%를 넘는다").doesNotContain("110.75")
			.doesNotContain("70.5");
	}

	@Test
	@DisplayName("분배금은 (종목코드, 지급기준일)로 upsert되고 응답에서 빠진 과거 건은 지워지지 않는다. 변경 로그에 금액은 없다")
	void upsertsDistributionsAndKeepsOldOnes(CapturedOutput output) {
		jdbc.update(
			"INSERT INTO etf_distribution_staging (ticker, record_date, pay_date, amount_per_share, updated_at) "
				+ "VALUES (?, '2025-11-28', '2025-12-02', 77, ?)",
			TICKER, LocalDateTime.of(2026, 1, 1, 0, 0));
		jdbc.update(
			"INSERT INTO etf_distribution_staging (ticker, record_date, pay_date, amount_per_share, updated_at) "
				+ "VALUES (?, '2026-11-30', '2026-12-02', 100, ?)",
			TICKER, LocalDateTime.of(2026, 1, 1, 0, 0));

		save(TICKER, RESPONSE);

		List<Map<String, Object>> rows = jdbc.queryForList(
			"SELECT record_date, amount_per_share FROM etf_distribution_staging WHERE ticker = ? ORDER BY record_date",
			TICKER);
		assertThat(rows).hasSize(2);
		assertThat((BigDecimal)rows.get(0).get("amount_per_share")).isEqualByComparingTo("77");
		assertThat((BigDecimal)rows.get(1).get("amount_per_share")).isEqualByComparingTo("120");
		assertThat(output).contains("분배금이 바뀌었다").doesNotContain("120.00");
	}

	private void save(String ticker, String body) {
		JsonNode tree = EtfroProductParser.readTree(body);
		store.save(ticker, tree, EtfroProductDetailParser.parse(tree), TARGET_DATE);
	}

	/** 공개 etf 행 없이 준비 테이블에만 넣는다. 공개 전 신규 상장 종목과 같다(V14로 스냅샷의 etf FK가 없다) */
	private void insertStagingEtf(String ticker) {
		insertEtfRow("etf_staging", ticker);
	}

	private void insertPublishedEtf(String ticker) {
		insertEtfRow("etf", ticker);
	}

	private void insertEtfRow(String table, String ticker) {
		LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbc.update("INSERT INTO " + table + " (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, '가짜 ETF', 'LISTED', ?, ?)", ticker, createdAt, createdAt);
	}

	private void insertFailed(String ticker, LocalDate baseDate) {
		failedItemMapper.upsert(BatchJob.ETFRO_DAILY, baseDate, ticker, BatchErrorType.TRANSIENT_CALL, "가짜 사유",
			LocalDateTime.of(2026, 1, 1, 0, 0));
	}

	private List<String> failedTickers(LocalDate baseDate) {
		return failedItemMapper.findAll(BatchJob.ETFRO_DAILY, baseDate).stream().map(BatchFailedItem::ticker).toList();
	}

	private int count(String table, String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE ticker = ?", Integer.class, ticker);
	}
}
