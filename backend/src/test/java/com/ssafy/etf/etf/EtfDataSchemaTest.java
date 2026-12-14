package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * ETF 데이터 테이블 스키마 (Issue #28, ERD 7절·8절 publish_state, ADR 0030). 배치 코드 없이 Flyway만으로 만들어진 스키마를 본다.
 */
@DbTest
class EtfDataSchemaTest {

	/** 공개 테이블과 그 기본키 (ERD 7절). */
	private static final Map<String, List<String>> PUBLISHED_PRIMARY_KEYS = Map.ofEntries(
		Map.entry("etf", List.of("ticker")),
		Map.entry("etf_price_daily", List.of("ticker", "base_date")),
		Map.entry("etf_current_price", List.of("ticker")),
		Map.entry("etf_fee", List.of("ticker")),
		Map.entry("etf_fee_change", List.of("id")),
		Map.entry("etf_holding", List.of("ticker", "holding_rank")),
		Map.entry("etf_holding_top10_snapshot", List.of("ticker", "base_date", "holding_rank")),
		Map.entry("etf_distribution", List.of("ticker", "record_date")),
		Map.entry("etf_risk_level", List.of("ticker")),
		Map.entry("etf_embedding", List.of("ticker")));

	/** 준비 테이블이 있는 공개 테이블 (ADR 0030). */
	/** 기준일별로 쌓는 테이블. 준비 테이블과 FK가 없다 */
	private static final List<String> DAILY_TABLES = List.of("etf_price_daily", "etf_holding_top10_snapshot");

	private static final List<String> STAGED_TABLES = List.of("etf", "etf_current_price", "etf_fee", "etf_holding",
		"etf_distribution", "etf_risk_level");

	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("빈 DB에 Flyway만 적용해도 ETF 공개 테이블, 준비 테이블, publish_state가 모두 만들어진다")
	void createsAllEtfDataTables() {
		List<String> tables = jdbc.queryForList(
			"SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()", String.class);

		assertThat(tables).containsAll(PUBLISHED_PRIMARY_KEYS.keySet());
		assertThat(tables).containsAll(STAGED_TABLES.stream().map(table -> table + "_staging").toList());
		assertThat(tables).contains("publish_state");
	}

	@Test
	@DisplayName("공개 테이블과 publish_state의 기본키는 ERD 7절·8절과 같고 유니크 키는 따로 없다")
	void keysMatchErd() {
		PUBLISHED_PRIMARY_KEYS.forEach((table, key) -> assertThat(primaryKey(table)).as(table).isEqualTo(key));
		assertThat(primaryKey("publish_state")).isEqualTo(List.of("id"));

		List<String> tables = new ArrayList<>(PUBLISHED_PRIMARY_KEYS.keySet());
		STAGED_TABLES.forEach(table -> tables.add(table + "_staging"));
		tables.add("publish_state");
		tables.forEach(table -> assertThat(uniqueKeyCount(table)).as(table).isZero());
	}

	private Integer uniqueKeyCount(String table) {
		return jdbc.queryForObject("""
			SELECT COUNT(*) FROM information_schema.table_constraints
			WHERE table_schema = DATABASE() AND table_name = ? AND constraint_type = 'UNIQUE'
			""", Integer.class, table);
	}

	@Test
	@DisplayName("기준일별로 쌓는 두 테이블을 뺀 공개 테이블은 ticker로 etf를 가리키고, publish_state는 FK가 없다")
	void childTablesReferenceEtf() {
		PUBLISHED_PRIMARY_KEYS.keySet().stream()
			.filter(table -> !table.equals("etf") && !DAILY_TABLES.contains(table))
			.forEach(table -> assertThat(foreignKeys(table)).as(table).containsExactly("ticker -> etf.ticker"));
		assertThat(foreignKeys("etf")).isEmpty();
		assertThat(foreignKeys("publish_state")).isEmpty();
	}

	@Test
	@DisplayName("기준일별로 쌓는 시세·상위 10종목 스냅샷은 FK가 없어 공개 전 신규 종목의 행도 저장된다 (ADR 0030 2026-12-12 개정, Issue #215)")
	void dailyTablesHaveNoForeignKeys() {
		DAILY_TABLES.forEach(table -> assertThat(foreignKeys(table)).as(table).isEmpty());

		insertPriceDay("999999", "2026-12-04");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE ticker = '999999'",
			Integer.class)).isOne();
	}

	@Test
	@DisplayName("같은 종목의 같은 기준일 시세는 한 행만 저장된다")
	void rejectsDuplicatePriceDay() {
		insertEtf("000001");
		insertPriceDay("000001", "2026-12-04");

		assertThatThrownBy(() -> insertPriceDay("000001", "2026-12-04")).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("종목코드는 앞자리 0을 보존한다")
	void keepsLeadingZerosInTicker() {
		insertEtf("000020");

		assertThat(jdbc.queryForObject("SELECT ticker FROM etf WHERE ticker = '000020'", String.class))
			.isEqualTo("000020");
	}

	@Test
	@DisplayName("publish_state는 id 1인 한 행만 둘 수 있다")
	void publishStateHoldsOnlyOneRow() {
		// 로컬 DB에 이미 공개 기준일(id 1)이 있어도 돌도록 id 2만 넣어 본다
		assertThatThrownBy(() -> jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at)"
			+ " VALUES (2, '2026-12-05', '2026-12-05 09:00:00')")).isInstanceOf(DataAccessException.class)
			.hasMessageContaining("ck_publish_state_single_row");
	}

	@Test
	@DisplayName("준비 테이블은 짝이 되는 공개 테이블과 칼럼·키·인덱스·CHECK 제약이 같다")
	void stagingTablesMatchPublishedTables() {
		for (String table : STAGED_TABLES) {
			String staging = table + "_staging";
			assertThat(columns(staging)).as(staging).isEqualTo(columns(table)).isNotEmpty();
			assertThat(indexes(staging)).as(staging).isEqualTo(indexes(table));
			assertThat(checks(staging)).as(staging).isEqualTo(checks(table));
		}
	}

	@Test
	@DisplayName("준비 테이블은 FK가 없어 etf에 아직 없는 새 종목도 쓸 수 있다")
	void stagingTablesHaveNoForeignKeys() {
		STAGED_TABLES.forEach(table -> assertThat(foreignKeys(table + "_staging")).as(table).isEmpty());

		jdbc.update("INSERT INTO etf_current_price_staging (ticker, price_base_date, close_price, is_stale)"
			+ " VALUES ('999999', '2026-12-04', 10000, FALSE)");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_current_price_staging WHERE ticker = '999999'",
			Integer.class)).isOne();
	}

	@Test
	@DisplayName("etf와 etf_staging에 구성 공개 범위(종목 수·공개 범위)와 분배율 칼럼이 NULL 허용으로 있다 (Issue #250)")
	void addsDisclosureAndDistributionRateColumns() {
		for (String table : List.of("etf", "etf_staging")) {
			assertThat(columns(table)).as(table)
				.contains("holdings_count|int|YES|-|", "holdings_disclosure_policy|varchar(50)|YES|-|",
					"distribution_rate|decimal(10,6)|YES|-|");
		}
	}

	private List<String> primaryKey(String table) {
		return jdbc.queryForList("""
			SELECT column_name FROM information_schema.key_column_usage
			WHERE table_schema = DATABASE() AND table_name = ? AND constraint_name = 'PRIMARY'
			ORDER BY ordinal_position
			""", String.class, table);
	}

	private List<String> foreignKeys(String table) {
		return jdbc.queryForList("""
			SELECT CONCAT(column_name, ' -> ', referenced_table_name, '.', referenced_column_name)
			FROM information_schema.key_column_usage
			WHERE table_schema = DATABASE() AND table_name = ? AND referenced_table_name IS NOT NULL
			ORDER BY constraint_name, ordinal_position
			""", String.class, table);
	}

	private List<String> columns(String table) {
		return jdbc.queryForList("""
			SELECT CONCAT_WS('|', column_name, column_type, is_nullable, IFNULL(column_default, '-'), extra)
			FROM information_schema.columns
			WHERE table_schema = DATABASE() AND table_name = ?
			ORDER BY ordinal_position
			""", String.class, table);
	}

	private List<String> indexes(String table) {
		return jdbc.queryForList("""
			SELECT CONCAT_WS('|', index_name, non_unique, seq_in_index, column_name)
			FROM information_schema.statistics
			WHERE table_schema = DATABASE() AND table_name = ?
			ORDER BY index_name, seq_in_index
			""", String.class, table);
	}

	private List<String> checks(String table) {
		return jdbc.queryForList("""
			SELECT cc.check_clause
			FROM information_schema.table_constraints tc
			JOIN information_schema.check_constraints cc
			ON cc.constraint_schema = tc.constraint_schema AND cc.constraint_name = tc.constraint_name
			WHERE tc.table_schema = DATABASE() AND tc.table_name = ? AND tc.constraint_type = 'CHECK'
			ORDER BY cc.check_clause
			""", String.class, table);
	}

	private void insertEtf(String ticker) {
		jdbc.update("""
			INSERT INTO etf (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, '테스트ETF', 'LISTED', '2026-12-04 00:00:00', '2026-12-04 00:00:00')
			""", ticker);
	}

	private void insertPriceDay(String ticker, String baseDate) {
		jdbc.update("""
			INSERT INTO etf_price_daily (ticker, base_date, close_price, collected_at)
			VALUES (?, ?, 10000, '2026-12-04 07:00:00')
			""", ticker, baseDate);
	}
}
