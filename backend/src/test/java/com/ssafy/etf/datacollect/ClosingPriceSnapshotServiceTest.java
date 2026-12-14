package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 공개할 때 종가 스냅샷을 준비 테이블에 다시 만든다 (Issue #211, MVP-L01). 종목코드와 시세는 가짜 값이다.
 */
@DbTest
@Import(ClosingPriceSnapshotService.class)
class ClosingPriceSnapshotServiceTest {

	private static final LocalDate TARGET_DATE = LocalDate.of(2026, 12, 11);
	private static final LocalDate PREVIOUS_DATE = LocalDate.of(2026, 12, 10);
	private static final String TICKER = "900001";
	private static final String OTHER_TICKER = "900002";

	@Autowired
	private ClosingPriceSnapshotService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("목표 거래일 시세 행이 있는 ETF는 그 행의 종가·등락률·순자산총액·거래대금과 가격 기준일이 들어가고 종가 미갱신이 아니다")
	void rebuildsSnapshotFromTargetDatePriceRow() {
		insertEtf(TICKER);
		insertEtf(OTHER_TICKER);
		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("1.250000"), 5_000_000L, 900_000_000L);
		insertPrice(OTHER_TICKER, TARGET_DATE, 20_000L, new BigDecimal("-0.500000"), 7_000_000L, 800_000_000L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(TARGET_DATE));
		assertThat(row.get("close_price")).isEqualTo(10_000L);
		assertThat((BigDecimal)row.get("change_rate")).isEqualByComparingTo("1.25");
		assertThat(row.get("trade_value")).isEqualTo(5_000_000L);
		assertThat(row.get("net_assets")).isEqualTo(900_000_000L);
		assertThat(row.get("is_stale")).isEqualTo(false);
		assertThat(stagingRow(OTHER_TICKER).get("close_price")).isEqualTo(20_000L);
	}

	@Test
	@DisplayName("시세 행에 없는 값은 종가 스냅샷에서도 비어 있다")
	void keepsMissingValuesEmpty() {
		insertEtf(TICKER);
		insertPrice(TICKER, TARGET_DATE, 10_000L, null, null, null);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("change_rate")).isNull();
		assertThat(row.get("trade_value")).isNull();
		assertThat(row.get("net_assets")).isNull();
		assertThat(row.get("is_stale")).isEqualTo(false);
	}

	@Test
	@DisplayName("실제 시세 행이 한 번도 없는 ETF는 종가 스냅샷 행을 만들지 않는다")
	void skipsEtfWithoutAnyPriceRow() {
		insertEtf(TICKER);

		service.rebuild(TARGET_DATE);

		assertThat(stagingCount(TICKER)).isZero();
	}

	@Test
	@DisplayName("그 ETF의 목표 거래일 시세만 빠지면 마지막 실제 종가·순자산총액과 그 날짜로 종가 미갱신이 되고 등락률·거래대금은 비어 있다")
	void marksStaleWithLastActualPriceWhenTargetDateRowMissing() {
		insertEtf(TICKER);
		insertPrice(TICKER, LocalDate.of(2026, 12, 9), 9_000L, new BigDecimal("0.100000"), 1_000_000L, 700_000_000L);
		insertPrice(TICKER, PREVIOUS_DATE, 9_500L, new BigDecimal("5.555556"), 3_000_000L, 750_000_000L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(PREVIOUS_DATE));
		assertThat(row.get("close_price")).isEqualTo(9_500L);
		assertThat(row.get("net_assets")).isEqualTo(750_000_000L);
		assertThat(row.get("is_stale")).isEqualTo(true);
		assertThat(row.get("change_rate")).isNull();
		assertThat(row.get("trade_value")).isNull();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE ticker = ? AND base_date = ?",
			Integer.class, TICKER, TARGET_DATE)).isZero();
	}

	@Test
	@DisplayName("등락률은 가장 최근 거래일 시세 행의 등락률이다")
	void usesChangeRateOfLatestPriceRow() {
		insertEtf(TICKER);
		insertPrice(TICKER, PREVIOUS_DATE, 9_500L, new BigDecimal("5.555556"), 3_000_000L, 750_000_000L);
		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("-2.000000"), 5_000_000L, 900_000_000L);

		service.rebuild(TARGET_DATE);

		assertThat((BigDecimal)stagingRow(TICKER).get("change_rate")).isEqualByComparingTo("-2");
	}

	@Test
	@DisplayName("목표 거래일보다 뒤의 시세 행은 쓰지 않는다")
	void ignoresPriceRowsAfterTargetDate() {
		insertEtf(TICKER);
		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("1.000000"), 5_000_000L, 900_000_000L);
		insertPrice(TICKER, LocalDate.of(2026, 12, 14), 11_000L, new BigDecimal("10.000000"), 6_000_000L, 990_000_000L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(TARGET_DATE));
		assertThat(row.get("close_price")).isEqualTo(10_000L);
		assertThat(row.get("is_stale")).isEqualTo(false);
	}

	@Test
	@DisplayName("다시 만들기는 준비 테이블에만 쓰고 공개 종가 스냅샷은 바꾸지 않는다")
	void doesNotTouchPublishedSnapshot() {
		insertEtf(TICKER);
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, trade_value, "
			+ "net_assets, is_stale) VALUES (?, ?, 9500, NULL, NULL, 750000000, FALSE)", TICKER, PREVIOUS_DATE);
		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("1.000000"), 5_000_000L, 900_000_000L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> published = jdbc.queryForMap("SELECT * FROM etf_current_price WHERE ticker = ?", TICKER);
		assertThat(published.get("price_base_date")).isEqualTo(Date.valueOf(PREVIOUS_DATE));
		assertThat(published.get("close_price")).isEqualTo(9_500L);
		assertThat(stagingRow(TICKER).get("close_price")).isEqualTo(10_000L);
	}

	@Test
	@DisplayName("새 시세 행이 쌓여도 다시 만들기 전에는 준비 테이블 값이 그대로이고, 다시 만들면 새 값으로 덮어쓴다")
	void keepsStagingUntilNextRebuild() {
		insertEtf(TICKER);
		insertPrice(TICKER, PREVIOUS_DATE, 9_500L, new BigDecimal("5.555556"), 3_000_000L, 750_000_000L);
		service.rebuild(PREVIOUS_DATE);

		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("-2.000000"), 5_000_000L, 900_000_000L);
		assertThat(stagingRow(TICKER).get("close_price")).isEqualTo(9_500L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(TARGET_DATE));
		assertThat(row.get("close_price")).isEqualTo(10_000L);
		assertThat(stagingCount(TICKER)).isEqualTo(1);
	}

	@Test
	@DisplayName("이미 있는 종가 스냅샷 행을 정상 → 종가 미갱신 → 정상으로 다시 만들면 모든 값이 그때마다 바뀐다")
	void overwritesEveryValueOfExistingRow() {
		LocalDate nextDate = LocalDate.of(2026, 12, 14);
		insertEtf(TICKER);
		insertPrice(TICKER, PREVIOUS_DATE, 9_500L, new BigDecimal("5.555556"), 3_000_000L, 750_000_000L);

		service.rebuild(PREVIOUS_DATE);
		assertSnapshot(TICKER, PREVIOUS_DATE, 9_500L, "5.555556", 3_000_000L, 750_000_000L, false);

		service.rebuild(TARGET_DATE);
		assertSnapshot(TICKER, PREVIOUS_DATE, 9_500L, null, null, 750_000_000L, true);

		insertPrice(TICKER, nextDate, 10_000L, new BigDecimal("-1.000000"), 5_000_000L, null);
		service.rebuild(nextDate);
		assertSnapshot(TICKER, nextDate, 10_000L, "-1", 5_000_000L, null, false);
	}

	@Test
	@DisplayName("다시 만든 결과에 없는 준비 테이블 행(준비 종목이 아니거나 목표 거래일 이하 시세 행이 없는 종목)은 지운다")
	void removesStagingRowsOutsideRebuiltSnapshot() {
		insertEtf(TICKER);
		insertEtf(OTHER_TICKER);
		insertPrice(TICKER, TARGET_DATE, 10_000L, new BigDecimal("1.000000"), 5_000_000L, 900_000_000L);
		insertPrice(OTHER_TICKER, LocalDate.of(2026, 12, 14), 20_000L, new BigDecimal("1.000000"), 7_000_000L,
			800_000_000L);
		service.rebuild(LocalDate.of(2026, 12, 14));
		jdbc.update("INSERT INTO etf_current_price_staging (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES ('900003', ?, 30000, NULL, NULL, NULL, FALSE)", PREVIOUS_DATE);

		service.rebuild(TARGET_DATE);

		assertThat(stagingRow(TICKER).get("price_base_date")).isEqualTo(Date.valueOf(TARGET_DATE));
		assertThat(stagingCount(OTHER_TICKER)).isZero();
		assertThat(stagingCount("900003")).isZero();
	}

	@Test
	@DisplayName("상장폐지 ETF는 마지막 실제 종가를 두되 종가 미갱신이 아니다(종가 미갱신은 상장 상태인 ETF만)")
	void doesNotMarkDelistedEtfAsStale() {
		insertEtf(TICKER, "DELISTED");
		insertPrice(TICKER, PREVIOUS_DATE, 9_500L, new BigDecimal("5.555556"), 3_000_000L, 750_000_000L);

		service.rebuild(TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(PREVIOUS_DATE));
		assertThat(row.get("close_price")).isEqualTo(9_500L);
		assertThat(row.get("is_stale")).isEqualTo(false);
		assertThat(row.get("change_rate")).isNull();
		assertThat(row.get("trade_value")).isNull();
	}

	private void insertEtf(String ticker) {
		insertEtf(ticker, "LISTED");
	}

	/** 공개 {@code etf}에도 넣는다. 지금 V5의 {@code etf_price_daily}·{@code etf_current_price}에 FK가 있어서다 */
	private void insertEtf(String ticker, String listingStatus) {
		LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 0, 0);
		for (String table : new String[] {"etf", "etf_staging"}) {
			jdbc.update("INSERT INTO " + table + " (ticker, name, listing_status, created_at, updated_at) "
				+ "VALUES (?, ?, ?, ?, ?)", ticker, "가짜 ETF " + ticker, listingStatus, createdAt, createdAt);
		}
	}

	private void insertPrice(String ticker, LocalDate baseDate, long closePrice, BigDecimal changeRate,
		Long tradeValue, Long netAssets) {
		jdbc.update(
			"INSERT INTO etf_price_daily (ticker, base_date, close_price, change_rate, trade_value, net_assets, "
				+ "collected_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
			ticker, baseDate, closePrice, changeRate, tradeValue,
			netAssets, baseDate.atTime(16, 0));
	}

	private void assertSnapshot(String ticker, LocalDate priceBaseDate, long closePrice, String changeRate,
		Long tradeValue, Long netAssets, boolean stale) {
		Map<String, Object> row = stagingRow(ticker);
		assertThat(row.get("price_base_date")).isEqualTo(Date.valueOf(priceBaseDate));
		assertThat(row.get("close_price")).isEqualTo(closePrice);
		if (changeRate == null) {
			assertThat(row.get("change_rate")).isNull();
		} else {
			assertThat((BigDecimal)row.get("change_rate")).isEqualByComparingTo(changeRate);
		}
		assertThat(row.get("trade_value")).isEqualTo(tradeValue);
		assertThat(row.get("net_assets")).isEqualTo(netAssets);
		assertThat(row.get("is_stale")).isEqualTo(stale);
	}

	private Map<String, Object> stagingRow(String ticker) {
		return jdbc.queryForMap("SELECT * FROM etf_current_price_staging WHERE ticker = ?", ticker);
	}

	private int stagingCount(String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_current_price_staging WHERE ticker = ?", Integer.class,
			ticker);
	}
}
