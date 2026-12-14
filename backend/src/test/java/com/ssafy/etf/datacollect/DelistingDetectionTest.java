package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 상장폐지 감지 (Issue #224, data-pipeline.md 신규 상장·상장폐지). {@code KRX_DAILY}가 성공한 거래일마다 KRX 목록과 준비 테이블을 비교한다.
 * KRX는 부르지 않고 가짜 응답을 쓴다. 종목코드(994xxx)·이름·수치·기준일(2098년)은 가짜 값이다.
 */
@DbTest
@Import({KrxDailyPriceService.class, KrxDailyPriceWriter.class, DelistingDetector.class,
	EtfBaseAttributeService.class, TradingCalendarService.class, BatchRunLogService.class,
	DelistingDetectionTest.Config.class})
class DelistingDetectionTest {

	/** 2098-03-03(월)부터 이어지는 거래일 */
	private static final LocalDate DAY1 = LocalDate.of(2098, 3, 3);
	private static final LocalDate DAY2 = LocalDate.of(2098, 3, 4);
	private static final LocalDate DAY3 = LocalDate.of(2098, 3, 5);
	private static final LocalDate DAY4 = LocalDate.of(2098, 3, 6);

	/** 하루 행 수. 제외 행 1개가 1%를 넘지 않게 100개 이상 둔다 */
	private static final int COUNT = 120;
	private static final String TARGET = "994000";
	private static final String OTHER = "994001";

	@Autowired
	private KrxDailyPriceService service;
	@Autowired
	private KrxDailyPriceClient client;
	@Autowired
	private BatchRunLogService logService;
	@MockitoSpyBean
	private DelistingDetector detector;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2098-03-06T23:30:00Z"));
		}

		@Bean
		KrxDailyPriceClient krxDailyPriceClient() {
			return mock(KrxDailyPriceClient.class);
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		reset(client);
	}

	@Test
	@DisplayName("성공한 KRX 수집에서 하루만 빠진 종목은 상장 상태로 남고 missing_since에 그 거래일이 남는다")
	void missingOnceKeepsListedAndRecordsMissingSince() {
		daily(DAY1, all());

		daily(DAY2, without(TARGET));

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
			.containsEntry("missing_since", date(DAY2)).containsEntry("delisted_detected_on", null);
		assertThat(state(OTHER)).containsEntry("missing_since", null);
	}

	@Test
	@DisplayName("다음 성공한 KRX 수집에서도 빠지면 상장폐지로 표시되고 처음 빠진 거래일이 감지일로 남는다")
	void missingOnTwoSuccessfulDailyRunsMarksDelisted() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));

		daily(DAY3, without(TARGET));

		assertThat(state(TARGET)).containsEntry("listing_status", "DELISTED")
			.containsEntry("delisted_detected_on", date(DAY2)).containsEntry("missing_since", null);
		assertThat(state(OTHER)).containsEntry("listing_status", "LISTED");
	}

	@Test
	@DisplayName("유예 중인 종목이 다시 나타나면 missing_since가 지워진다")
	void reappearingDuringGraceClearsMissingSince() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));

		daily(DAY3, all());

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED").containsEntry("missing_since", null);
	}

	@Test
	@DisplayName("KRX_DAILY가 실패한 날은 연속 일수에 들어가지 않고 유예를 초기화하지도 않는다")
	void failedDailyRunDoesNotCountOrReset() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));
		when(client.fetch(DAY3)).thenReturn(List.of());

		assertThat(collect(DAY3, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
			.containsEntry("missing_since", date(DAY2));
		// 일상 수집은 KRX_DAILY 전에 빠진 날을 누락분 채우기로 채운다(data-pipeline.md 일상 수집 1단계)
		backfill(DAY3, all());
		daily(DAY4, without(TARGET));
		assertThat(state(TARGET)).containsEntry("listing_status", "DELISTED")
			.containsEntry("delisted_detected_on", date(DAY2));
	}

	@Test
	@DisplayName("직전 거래일 비교 건수가 없어 90% 검사를 하지 못한 날은 감지하지 않아 세지도 초기화하지도 않는다")
	void uncheckedCountDayDoesNotCountOrReset() {
		daily(DAY1, all());
		daily(DAY2, without(OTHER));
		when(client.fetch(DAY3)).thenReturn(List.of());
		collect(DAY3, BatchJob.KRX_DAILY);

		daily(DAY4, without(TARGET, OTHER));

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED").containsEntry("missing_since", null);
		assertThat(state(OTHER)).containsEntry("listing_status", "LISTED")
			.containsEntry("missing_since", date(DAY2));
		assertThat(jdbc.queryForObject(
			"SELECT error_message FROM batch_run_log WHERE job_name = 'KRX_DAILY' AND base_date = ?", String.class,
			DAY4)).isEqualTo(KrxDailyPriceService.DETECTION_SKIPPED_UNCHECKED);
	}

	@Test
	@DisplayName("더 늦은 기준일의 KRX_DAILY가 이미 성공했으면 지난 기준일을 다시 실행해도 상장 상태·유예·감지일이 바뀌지 않는다")
	void rerunOfEarlierBaseDateKeepsLatestState() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));
		daily(DAY3, without(TARGET));
		daily(DAY4, without(TARGET, OTHER));

		daily(DAY2, all());

		assertThat(state(TARGET)).containsEntry("listing_status", "DELISTED")
			.containsEntry("delisted_detected_on", date(DAY2));
		assertThat(state(OTHER)).containsEntry("missing_since", date(DAY4));
		assertThat(priceCount(DAY2)).isEqualTo(COUNT);
	}

	@Test
	@DisplayName("누락분 채우기로 채운 날은 연속 일수에 들어가지 않고 유예를 초기화하지도 않는다")
	void backfillDoesNotCountOrReset() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));

		backfill(DAY3, without(TARGET));
		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
			.containsEntry("missing_since", date(DAY2));
		backfill(DAY3, all());
		assertThat(state(TARGET)).containsEntry("missing_since", date(DAY2));
		backfill(DAY1, without(OTHER));
		assertThat(state(OTHER)).containsEntry("missing_since", null);
		verify(detector, never()).detect(eq(DAY3), anySet(), anyBoolean());
	}

	@Test
	@DisplayName("가장 늦은 기준일의 재실행이 실패해 SUCCESS가 아니어도, 그보다 이른 기준일을 다시 실행하면 감지하지 않는다")
	void earlierRerunAfterLatestRerunFailedKeepsLatestState() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));
		daily(DAY3, without(TARGET));
		when(client.fetch(DAY3)).thenReturn(List.of());
		assertThat(collect(DAY3, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

		daily(DAY2, all());

		assertThat(state(TARGET)).containsEntry("listing_status", "DELISTED")
			.containsEntry("delisted_detected_on", date(DAY2));
	}

	@Test
	@DisplayName("검증에서 제외했지만 종목코드를 알 수 있는 종목은 그날 목록에 있는 것으로 본다")
	void validationExcludedTickerCountsAsPresent() {
		daily(DAY1, all());
		List<Map<String, String>> day2 = all();
		day2.getFirst().put("TDD_CLSPRC", "0");
		daily(DAY2, day2);
		List<Map<String, String>> day3 = all();
		day3.getFirst().put("TDD_CLSPRC", "");
		daily(DAY3, day3);

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED").containsEntry("missing_since", null);
	}

	@Test
	@DisplayName("종목코드가 빈 행은 판정에 쓰지 않아 그 행의 종목은 빠진 것으로 보지만 유예로 보호된다")
	void unidentifiedRowIsProtectedByGrace() {
		daily(DAY1, all());
		List<Map<String, String>> day2 = all();
		day2.getFirst().put("ISU_CD", "");
		daily(DAY2, day2);

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
			.containsEntry("missing_since", date(DAY2));
		daily(DAY3, all());
		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED").containsEntry("missing_since", null);
	}

	@Test
	@DisplayName("상장폐지로 바꾼 종목이 다시 나타나면 상장 상태로 돌아가고 감지일·폐지일이 지워진다")
	void reappearingDelistedReturnsToListedAndClearsDates() {
		daily(DAY1, all());
		daily(DAY2, without(TARGET));
		daily(DAY3, without(TARGET));
		jdbc.update("UPDATE etf_staging SET delisted_on = ? WHERE ticker = ?", DAY3, TARGET);

		daily(DAY4, all());

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
			.containsEntry("delisted_detected_on", null).containsEntry("delisted_on", null)
			.containsEntry("missing_since", null);
	}

	@Test
	@DisplayName("상장폐지된 ETF의 기본 데이터와 지난 시세 행은 지워지지 않고 남는다")
	void delistedKeepsBaseDataAndPrices() {
		daily(DAY1, all());
		jdbc.update("UPDATE etf_staging SET isin = 'KR7994000000', issuer = '가짜운용' WHERE ticker = ?", TARGET);
		daily(DAY2, without(TARGET));

		daily(DAY3, without(TARGET));

		assertThat(jdbc.queryForMap("SELECT name, isin, issuer, listing_status FROM etf_staging WHERE ticker = ?",
			TARGET)).containsEntry("name", "가짜ETF " + TARGET).containsEntry("isin", "KR7994000000")
			.containsEntry("issuer", "가짜운용").containsEntry("listing_status", "DELISTED");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE ticker = ? AND base_date = ?",
			Integer.class, TARGET, DAY1)).isOne();
	}

	@Test
	@DisplayName("거래정지 종목(시가·거래량 0, 종가 있음)은 목록에 있는 것으로 보고 상장폐지로 표시하지 않는다")
	void haltedRowWithZeroOpenAndVolumeStaysListed() {
		daily(DAY1, all());
		daily(DAY2, halted(all()));

		daily(DAY3, halted(all()));

		assertThat(state(TARGET)).containsEntry("listing_status", "LISTED").containsEntry("missing_since", null);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE ticker = ? AND base_date = ?",
			Integer.class, TARGET, DAY3)).isOne();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("감지가 실패하면 시세·감지 결과·SUCCESS가 모두 롤백되고, 다시 실행하면 처음 실행한 것과 결과가 같다")
	void detectionFailureRollsBackAndRerunGivesSameResult() {
		List<Map<String, Object>> others = otherStagingStates();
		try {
			daily(DAY1, all());
			daily(DAY2, without(TARGET));
			List<Map<String, String>> day3 = without(TARGET, OTHER);
			given(DAY3, day3);
			doThrow(new IllegalStateException("가짜 감지 오류")).when(detector).detect(eq(DAY3), anySet(), anyBoolean());

			assertThat(collect(DAY3, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

			assertThat(priceCount(DAY3)).isZero();
			assertThat(history(DAY3)).isEqualTo("FAILED");
			assertThat(state(TARGET)).containsEntry("listing_status", "LISTED")
				.containsEntry("missing_since", date(DAY2));
			assertThat(state(OTHER)).containsEntry("missing_since", null);

			doCallRealMethod().when(detector).detect(any(), anySet(), anyBoolean());
			assertThat(collect(DAY3, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.SUCCESS);

			assertThat(priceCount(DAY3)).isEqualTo(COUNT - 2);
			assertThat(state(TARGET)).containsEntry("listing_status", "DELISTED")
				.containsEntry("delisted_detected_on", date(DAY2));
			assertThat(state(OTHER)).containsEntry("listing_status", "LISTED")
				.containsEntry("missing_since", date(DAY3));
		} finally {
			cleanUp(others);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("기준일 트랜잭션 커밋이 실패하면 시세·감지 결과가 남지 않고 그 시도는 RUNNING이 아니라 FAILED로 남는다")
	void commitFailureRecordsFailed() {
		List<Map<String, Object>> others = otherStagingStates();
		try {
			daily(DAY1, all());
			given(DAY2, without(TARGET));
			doAnswer(invocation -> {
				TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
					@Override
					public void beforeCommit(boolean readOnly) {
						throw new IllegalStateException("가짜 커밋 오류");
					}
				});
				return invocation.callRealMethod();
			}).when(detector).detect(eq(DAY2), anySet(), anyBoolean());

			assertThat(collect(DAY2, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

			assertThat(history(DAY2)).isEqualTo("FAILED");
			assertThat(priceCount(DAY2)).isZero();
			assertThat(state(TARGET)).containsEntry("missing_since", null);
		} finally {
			cleanUp(others);
		}
	}

	private void daily(LocalDate baseDate, List<Map<String, String>> rows) {
		given(baseDate, rows);
		assertThat(collect(baseDate, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.SUCCESS);
	}

	private void backfill(LocalDate baseDate, List<Map<String, String>> rows) {
		given(baseDate, rows);
		assertThat(collect(baseDate, BatchJob.KRX_BACKFILL)).isEqualTo(BatchStatus.SUCCESS);
	}

	private BatchStatus collect(LocalDate baseDate, BatchJob job) {
		return service.collect(new BatchRunContext(logService), baseDate, job);
	}

	private void given(LocalDate baseDate, List<Map<String, String>> rows) {
		String basDd = baseDate.format(DateTimeFormatter.BASIC_ISO_DATE);
		rows.forEach(row -> row.put("BAS_DD", basDd));
		when(client.fetch(baseDate)).thenReturn(rows);
	}

	/** 가짜 KRX 행 {@link #COUNT}개. 종목코드는 994000부터다 */
	private static List<Map<String, String>> all() {
		List<Map<String, String>> rows = new ArrayList<>();
		for (int i = 0; i < COUNT; i++) {
			rows.add(KrxDayValidatorTest.row("994%03d".formatted(i)));
		}
		return rows;
	}

	private static List<Map<String, String>> without(String... tickers) {
		Set<String> excluded = Set.of(tickers);
		List<Map<String, String>> rows = all();
		rows.removeIf(row -> excluded.contains(row.get("ISU_CD")));
		return rows;
	}

	/** 실측한 거래정지 행의 형태: 시가·고가·저가·거래량·거래대금이 0이고 종가는 있다 */
	private static List<Map<String, String>> halted(List<Map<String, String>> rows) {
		Map<String, String> row = rows.getFirst();
		row.put("TDD_OPNPRC", "0");
		row.put("TDD_HGPRC", "0");
		row.put("TDD_LWPRC", "0");
		row.put("ACC_TRDVOL", "0");
		row.put("ACC_TRDVAL", "0");
		row.put("CMPPREVDD_PRC", "0");
		row.put("FLUC_RT", "0.00");
		return rows;
	}

	private Map<String, Object> state(String ticker) {
		return jdbc.queryForMap("""
			SELECT listing_status, missing_since, delisted_detected_on, delisted_on
			FROM etf_staging WHERE ticker = ?
			""", ticker);
	}

	private static java.sql.Date date(LocalDate date) {
		return java.sql.Date.valueOf(date);
	}

	private int priceCount(LocalDate baseDate) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE base_date = ?", Integer.class,
			baseDate);
	}

	private String history(LocalDate baseDate) {
		return jdbc.queryForObject("SELECT status FROM batch_run_log WHERE job_name = 'KRX_DAILY' AND base_date = ?",
			String.class, baseDate);
	}

	/** 가짜 종목 밖의 준비 테이블 행의 상장 상태. 로컬 DB({@code TEST_DB=local})에는 실제 종목이 있을 수 있다 */
	private List<Map<String, Object>> otherStagingStates() {
		return jdbc.queryForList("""
			SELECT ticker, listing_status, missing_since, delisted_detected_on, delisted_on, updated_at
			FROM etf_staging WHERE ticker NOT BETWEEN '994000' AND '994999'
			""");
	}

	/** 커밋하는 테스트가 남긴 행을 지우고, 가짜 종목 밖의 행은 테스트 전 상장 상태로 되돌린다 */
	private void cleanUp(List<Map<String, Object>> others) {
		jdbc.update("DELETE FROM etf_price_daily WHERE base_date BETWEEN ? AND ?", DAY1, DAY4);
		jdbc.update("DELETE FROM etf_staging WHERE ticker BETWEEN '994000' AND '994999'");
		others.forEach(row -> jdbc.update("""
			UPDATE etf_staging
			SET listing_status = ?, missing_since = ?, delisted_detected_on = ?, delisted_on = ?, updated_at = ?
			WHERE ticker = ?
			""", row.get("listing_status"), row.get("missing_since"), row.get("delisted_detected_on"),
			row.get("delisted_on"), row.get("updated_at"), row.get("ticker")));
		jdbc.update("DELETE FROM batch_failed_item WHERE base_date BETWEEN ? AND ?", DAY1, DAY4);
		jdbc.update("DELETE FROM batch_run_log WHERE base_date BETWEEN ? AND ?", DAY1, DAY4);
	}
}
