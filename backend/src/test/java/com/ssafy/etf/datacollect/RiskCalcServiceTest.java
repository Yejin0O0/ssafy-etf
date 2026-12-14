package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 수집이 끝난 뒤 위험 수준을 계산해 준비 테이블에 쓴다 (Issue #230, data-pipeline.md 위험 수준 계산, risk-level.md 1-1). 종목코드(9930xx)·
 * 수치·기준일(2097년)은 가짜 값이다. 2097년에는 휴장일이 없어 평일이 모두 거래일이다.
 */
@DbTest
@Import({RiskCalcService.class, RiskLevelWriter.class, RiskLevelCalculator.class, TradingCalendarService.class,
	BatchRunLogService.class, RiskCalcServiceTest.Config.class})
class RiskCalcServiceTest {

	/** 계산 기준일 T. 금요일이다 */
	private static final LocalDate T = LocalDate.of(2097, 6, 7);
	private static final String NORMAL = "993001";
	private static final String GAP = "993002";
	private static final String NEW_LISTING = "993010";

	@Autowired
	private RiskCalcService service;
	@Autowired
	private BatchRunLogService logService;
	@MockitoSpyBean
	private RiskLevelCalculator calculator;
	@MockitoSpyBean
	private RiskLevelWriter writer;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2097-06-07T10:00:00Z"));
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("결과는 준비 테이블에만 쓰이고 공개 테이블은 바뀌지 않으며 RISK_CALC가 SUCCESS다")
	void writesStagingOnly() {
		insertStaging(NORMAL, null);
		insertPrices(NORMAL, RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T));
		insertPublished(NORMAL, 5);

		assertThat(calculate()).isEqualTo(BatchStatus.SUCCESS);

		assertThat(staging(NORMAL)).containsEntry("risk_level", 2).containsEntry("method", "STANDARD")
			.containsEntry("weeks_used", 156).containsEntry("calc_base_date", java.sql.Date.valueOf(T))
			.containsEntry("calc_period_start", java.sql.Date.valueOf(T.minusDays(7L * 156)))
			.containsEntry("calc_period_end", java.sql.Date.valueOf(T));
		assertThat(((Number)staging(NORMAL).get("volatility")).doubleValue()).isEqualTo(0.1809);
		assertThat(jdbc.queryForObject("SELECT risk_level FROM etf_risk_level WHERE ticker = ?", Integer.class,
			NORMAL)).isEqualTo(5);
		assertThat(history()).containsEntry("status", "SUCCESS");
	}

	@Test
	@DisplayName("상장폐지 종목은 계산하지 않고 준비 테이블의 이전 값을 그대로 둔다")
	void skipsDelistedEtfs() {
		insertStaging(NORMAL, null);
		jdbc.update("UPDATE etf_staging SET listing_status = 'DELISTED' WHERE ticker = ?", NORMAL);
		insertPreviousStaging(NORMAL, 3);

		calculate();

		assertThat(staging(NORMAL)).containsEntry("risk_level", 3);
	}

	@Test
	@DisplayName("종가 미갱신으로 유지한 값(현재 시세 준비 테이블)은 계산에 들어가지 않아, 그 주의 실제 시세 행이 없으면 null이다")
	void heldClosePriceIsNotUsed() {
		insertStaging(NORMAL, T.minusDays(7L * 156));
		NavigableMap<LocalDate, Long> closes = RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T);
		closes.remove(T);
		insertPrices(NORMAL, closes);
		jdbc.update("""
			INSERT INTO etf_current_price_staging (ticker, price_base_date, close_price, is_stale)
			VALUES (?, ?, 1000000000, TRUE)
			""", NORMAL, T);

		calculate();

		assertThat(staging(NORMAL)).containsEntry("risk_level", null).containsEntry("method", null);
	}

	@Test
	@DisplayName("계산이 예외로 끝나면 RISK_CALC가 FAILED이고 이전 위험 수준이 그대로다. 실제 종가가 없는 주간 구간이 있는 ETF는 이전 값 대신 null이다")
	void failureKeepsPreviousExceptGapEtfs() {
		insertStaging(NORMAL, null);
		insertPrices(NORMAL, RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T));
		insertPreviousStaging(NORMAL, 3);
		insertStaging(GAP, T.minusDays(7L * 156));
		NavigableMap<LocalDate, Long> gapCloses = RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T);
		gapCloses.remove(T.minusDays(7L * 20));
		insertPrices(GAP, gapCloses);
		insertPreviousStaging(GAP, 3);
		doThrow(new IllegalStateException("가짜 계산 오류")).when(calculator)
			.calculate(eq(T), argThat(target -> target.ticker().equals(NORMAL)), any(), anyBoolean());

		assertThat(calculate()).isEqualTo(BatchStatus.FAILED);

		assertThat(history()).containsEntry("status", "FAILED");
		assertThat(staging(NORMAL)).containsEntry("risk_level", 3);
		assertThat(staging(GAP)).containsEntry("risk_level", null).containsEntry("calc_base_date",
			java.sql.Date.valueOf(T));
	}

	@Test
	@DisplayName("KRX로만 추가돼 분류 칼럼이 모두 빈 종목이 있어도 전체 계산이 실패하지 않고 그 종목만 비운다")
	void krxOnlyStagingRowDoesNotFailRun() {
		insertStaging(NORMAL, null);
		insertPrices(NORMAL, RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T));
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, ?, 'LISTED', '2097-06-01 00:00:00', '2097-06-01 00:00:00')
			""", NEW_LISTING, "가짜ETF " + NEW_LISTING);
		jdbc.update("UPDATE etf_staging SET listed_date = ? WHERE ticker = ?", T.minusDays(70), NEW_LISTING);
		insertPrices(NEW_LISTING, RiskLevelCalculatorTest.alternating(10, 0.03, -0.02, T));

		assertThat(calculate()).isEqualTo(BatchStatus.SUCCESS);

		assertThat(staging(NORMAL)).containsEntry("risk_level", 2);
		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null).containsEntry("weeks_used", 10);
	}

	@Test
	@DisplayName("계산 실패 뒤 빈 주간 구간 종목을 비우지 못하면 그 사실이 RISK_CALC 이력 사유에 남는다")
	void failedClearIsRecordedInHistory() {
		insertStaging(NORMAL, null);
		insertPrices(NORMAL, RiskLevelCalculatorTest.alternating(156, 0.03, -0.02, T));
		doThrow(new IllegalStateException("가짜 계산 오류")).when(calculator)
			.calculate(eq(T), argThat(target -> target.ticker().equals(NORMAL)), any(), anyBoolean());
		doThrow(new IllegalStateException("가짜 저장 오류")).when(writer).saveUnavailable(eq(T), any());

		assertThat(calculate()).isEqualTo(BatchStatus.FAILED);

		assertThat(jdbc.queryForObject(
			"SELECT error_message FROM batch_run_log WHERE job_name = 'RISK_CALC' AND base_date = ?", String.class, T))
			.contains(RiskCalcService.CLEAR_FAILED);
	}

	@Test
	@DisplayName("초기 적재 범위의 가짜 시세로 계산하면 상장 3년 이상 ETF의 주간 수익률이 156개이고 대체 기준이 아니다")
	void initialLoadRangeGives156Weeks() {
		insertStaging(NORMAL, null);
		List<Object[]> rows = new ArrayList<>();
		long price = 1_000_000;
		for (LocalDate date = InitialLoadService.startDate(T); !date.isAfter(T); date = date.plusDays(1)) {
			if (date.getDayOfWeek().getValue() <= 5) {
				price += date.getDayOfMonth() % 2 == 0 ? 3_000 : -2_500;
				rows.add(new Object[] {NORMAL, date, price});
			}
		}
		insertPriceRows(rows);

		calculate();

		assertThat(staging(NORMAL)).containsEntry("weeks_used", 156).containsEntry("method", "STANDARD");
	}

	@Test
	@DisplayName("상장일이 없고 일부만 있으면, 첫 등장일 앞의 계산 기간 안 모든 거래일이 관측 가능할 때만 신규 상장으로 대체 기준을 쓴다")
	void newListingWhenAllEarlierDaysObservable() {
		givenNewListingCandidate();

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("method", "SHORT_HISTORY").containsEntry("weeks_used", 70);
	}

	@Test
	@DisplayName("첫 등장일 앞의 거래일에 KRX 성공 이력이 없으면 관측 불가라 미확인(null)이다")
	void unknownWhenEarlierDayHasNoKrxSuccess() {
		LocalDate[] days = givenNewListingCandidate();
		jdbc.update("DELETE FROM batch_run_log WHERE job_name = 'KRX_BACKFILL' AND base_date = ?", days[10]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null);
	}

	@Test
	@DisplayName("첫 등장일 앞의 거래일에 그 종목의 ④ 행이 있으면 관측 불가라 미확인(null)이다")
	void unknownWhenEarlierDayHasOwnValidationExclusion() {
		LocalDate[] days = givenNewListingCandidate();
		insertValidationExclusion(NEW_LISTING, days[0]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null);
	}

	@Test
	@DisplayName("첫 등장일 앞의 거래일에 종목코드를 알 수 없어 제외한 행이 있으면 관측 불가라 미확인(null)이다")
	void unknownWhenEarlierDayHasUnidentifiedRows() {
		LocalDate[] days = givenNewListingCandidate();
		jdbc.update("UPDATE batch_run_log SET unidentified_count = 1 WHERE job_name = 'KRX_BACKFILL' AND base_date = ?",
			days[days.length - 1]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null);
	}

	@Test
	@DisplayName("같은 날 성공한 KRX 이력 중 하나라도 식별 불가 행이 있으면 다른 이력이 0개여도 관측 불가다")
	void unknownWhenAnySuccessOfDayHasUnidentifiedRows() {
		LocalDate[] days = givenNewListingCandidate();
		jdbc.update("""
			INSERT INTO batch_run_log (job_name, base_date, status, total_count, success_count, fail_count,
				unidentified_count, retry_count, started_at, heartbeat_at, finished_at)
			VALUES ('KRX_DAILY', ?, 'SUCCESS', 3, 1, 2, 2, 0, '2097-06-07 09:00:00', '2097-06-07 09:00:00',
				'2097-06-07 09:01:00')
			""", days[3]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null);
	}

	@Test
	@DisplayName("식별 불가 행 수를 남기기 전의 이력(unidentified_count가 NULL)은 관측 불가로 본다")
	void unknownWhenUnidentifiedCountIsNull() {
		LocalDate[] days = givenNewListingCandidate();
		jdbc.update(
			"UPDATE batch_run_log SET unidentified_count = NULL WHERE job_name = 'KRX_BACKFILL' AND base_date = ?",
			days[5]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("risk_level", null);
	}

	@Test
	@DisplayName("다른 종목의 ④ 행은 이 종목의 관측 가능 여부에 영향을 주지 않는다")
	void otherTickerExclusionDoesNotBlock() {
		LocalDate[] days = givenNewListingCandidate();
		insertValidationExclusion("993099", days[0]);

		calculate();

		assertThat(staging(NEW_LISTING)).containsEntry("method", "SHORT_HISTORY");
	}

	private BatchStatus calculate() {
		return service.calculate(new BatchRunContext(logService), T);
	}

	/**
	 * 상장일이 없고 최근 70주만 시세가 있는 종목. 첫 등장일 앞의 계산 기간 안 평일마다 KRX_BACKFILL 성공 이력(식별 불가 0)을 넣는다.
	 *
	 * @return 이력을 넣은 거래일(오래된 순서)
	 */
	private LocalDate[] givenNewListingCandidate() {
		insertStaging(NEW_LISTING, null);
		NavigableMap<LocalDate, Long> closes = RiskLevelCalculatorTest.alternating(70, 0.03, -0.02, T);
		insertPrices(NEW_LISTING, closes);
		List<LocalDate> days = new ArrayList<>();
		for (LocalDate date = RiskLevelCalculator.windowStart(T); date.isBefore(closes.firstKey()); date = date
			.plusDays(1)) {
			if (date.getDayOfWeek().getValue() <= 5) {
				days.add(date);
			}
		}
		jdbc.batchUpdate("""
			INSERT INTO batch_run_log (job_name, base_date, status, total_count, success_count, fail_count,
				unidentified_count, retry_count, started_at, heartbeat_at, finished_at)
			VALUES ('KRX_BACKFILL', ?, 'SUCCESS', 1, 1, 0, 0, 0, '2097-06-07 09:00:00', '2097-06-07 09:00:00',
				'2097-06-07 09:01:00')
			""", days.stream().map(day -> new Object[] {day}).toList());
		return days.toArray(LocalDate[]::new);
	}

	private void insertStaging(String ticker, LocalDate listedDate) {
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, listed_date, asset_class, themes, is_short_term_cash, yield_multiple,
				listing_status, created_at, updated_at)
			VALUES (?, ?, ?, 'STOCK', JSON_ARRAY(), FALSE, 1, 'LISTED', '2097-06-01 00:00:00', '2097-06-01 00:00:00')
			""", ticker, "가짜ETF " + ticker, listedDate);
	}

	private void insertPrices(String ticker, Map<LocalDate, Long> closes) {
		insertPriceRows(closes.entrySet().stream()
			.map(close -> new Object[] {ticker, close.getKey(), close.getValue()})
			.toList());
	}

	private void insertPriceRows(List<Object[]> rows) {
		jdbc.batchUpdate("""
			INSERT INTO etf_price_daily (ticker, base_date, close_price, collected_at)
			VALUES (?, ?, ?, '2097-06-07 09:00:00')
			""", rows);
	}

	private void insertPreviousStaging(String ticker, int level) {
		jdbc.update("""
			INSERT INTO etf_risk_level_staging (ticker, risk_level, volatility, calc_base_date, method, weeks_used)
			VALUES (?, ?, 0.1200, '2097-06-06', 'STANDARD', 156)
			""", ticker, level);
	}

	private void insertPublished(String ticker, int level) {
		jdbc.update("""
			INSERT INTO etf (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, ?, 'LISTED', '2097-06-01 00:00:00', '2097-06-01 00:00:00')
			""", ticker, "가짜ETF " + ticker);
		jdbc.update("""
			INSERT INTO etf_risk_level (ticker, risk_level, volatility, calc_base_date, method, weeks_used)
			VALUES (?, ?, 0.0100, '2097-06-06', 'STANDARD', 156)
			""", ticker, level);
	}

	private void insertValidationExclusion(String ticker, LocalDate baseDate) {
		jdbc.update("""
			INSERT INTO batch_failed_item (job_name, base_date, ticker, error_type, error_message, created_at)
			VALUES ('KRX_BACKFILL', ?, ?, 'VALIDATION', '가짜 사유', '2097-06-07 09:00:00')
			""", baseDate, ticker);
	}

	private Map<String, Object> staging(String ticker) {
		return jdbc.queryForMap("""
			SELECT risk_level, volatility, calc_base_date, method, weeks_used, calc_period_start, calc_period_end,
				missing_reason
			FROM etf_risk_level_staging WHERE ticker = ?
			""", ticker);
	}

	private Map<String, Object> history() {
		return jdbc.queryForMap("SELECT status FROM batch_run_log WHERE job_name = 'RISK_CALC' AND base_date = ?", T);
	}
}
