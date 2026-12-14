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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * KRX 일별 시세를 기준일 하나 단위로 검증·저장한다 (Issue #215, data-pipeline.md 일상 수집·검증 규칙·실패 단위). KRX는 부르지 않고 가짜 응답을
 * 쓴다. 종목코드(991xxx)·이름·수치·기준일(2099년)은 가짜 값이다.
 */
@DbTest
@ExtendWith(OutputCaptureExtension.class)
@Import({KrxDailyPriceService.class, KrxDailyPriceWriter.class, DelistingDetector.class, EtfBaseAttributeService.class,
	TradingCalendarService.class, BatchRunLogService.class, KrxDailyPriceServiceTest.Config.class})
class KrxDailyPriceServiceTest {

	private static final LocalDate PREVIOUS = LocalDate.of(2099, 3, 10);
	private static final LocalDate BASE_DATE = LocalDate.of(2099, 3, 11);

	@Autowired
	private KrxDailyPriceService service;
	@Autowired
	private KrxDailyPriceClient client;
	@Autowired
	private BatchRunLogService logService;
	@MockitoSpyBean
	private EtfBaseAttributeService baseAttributeService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2099-03-11T23:30:00Z"));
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
	@DisplayName("검증을 통과한 종목 전체가 저장되고, 제외 종목은 ④로 남고, 비교 건수가 없으면 검사 불가가 이력에 남는다")
	void storesAllValidatedRowsOfBaseDate() {
		List<Map<String, String>> rows = rows(BASE_DATE, 200);
		rows.get(0).put("TDD_CLSPRC", "0");
		given(BASE_DATE, rows);

		BatchStatus status = collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		assertThat(priceCount(BASE_DATE)).isEqualTo(199);
		assertThat(priceCount(BASE_DATE, "991000")).isZero();
		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("status", "SUCCESS")
			.containsEntry("total_count", 200).containsEntry("success_count", 199).containsEntry("fail_count", 1)
			.containsEntry("error_message", KrxDailyPriceService.DETECTION_SKIPPED_UNCHECKED);
		assertThat(failedItems(BatchJob.KRX_DAILY, BASE_DATE)).containsExactly("991000:VALIDATION");
	}

	@Test
	@DisplayName("종목코드를 알 수 없어 제외한 행 수가 KRX_DAILY·KRX_BACKFILL 이력에 따로 남고, 중복 종목코드로 제외한 행은 그 수에 들어가지 않는다")
	void recordsUnidentifiedRowCount() {
		for (var job : List.of(BatchJob.KRX_DAILY, BatchJob.KRX_BACKFILL)) {
			LocalDate baseDate = job == BatchJob.KRX_DAILY ? BASE_DATE : PREVIOUS;
			List<Map<String, String>> rows = rows(baseDate, 400);
			rows.get(0).put("ISU_CD", "");
			rows.get(1).put("ISU_CD", "99100");
			rows.get(3).put("ISU_CD", rows.get(2).get("ISU_CD"));
			given(baseDate, rows);

			assertThat(collect(baseDate, job)).isEqualTo(BatchStatus.SUCCESS);

			assertThat(history(job, baseDate)).containsEntry("fail_count", 4).containsEntry("unidentified_count", 2);
		}
	}

	@Test
	@DisplayName("다시 실행하면 그 기준일의 시세 행과 실패 종목이 이번 검증 결과로 바뀌고, 이번에 제외한 종목의 지난 시세 행은 남지 않는다")
	void rerunReplacesFailedItems() {
		List<Map<String, String>> first = rows(BASE_DATE, 200);
		first.get(0).put("TDD_CLSPRC", "0");
		given(BASE_DATE, first);
		collect(BASE_DATE, BatchJob.KRX_DAILY);
		List<Map<String, String>> second = rows(BASE_DATE, 200);
		second.get(1).put("TDD_CLSPRC", "0");
		given(BASE_DATE, second);

		collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(failedItems(BatchJob.KRX_DAILY, BASE_DATE)).containsExactly("991001:VALIDATION");
		assertThat(priceCount(BASE_DATE, "991000")).isOne();
		assertThat(priceCount(BASE_DATE, "991001")).isZero();
		assertThat(priceCount(BASE_DATE)).isEqualTo(199);
		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("success_count", 199);
	}

	@Test
	@DisplayName("직전 거래일 성공 이력이 있으면 90% 검사를 하고, 미달이면 저장하지 않고 ④로 기록한다")
	void rejectsWhenCountBelowNinetyPercentOfPrevious() {
		insertSuccessHistory(BatchJob.KRX_BACKFILL, PREVIOUS, 100);
		given(BASE_DATE, rows(BASE_DATE, 89));

		assertThat(collect(BASE_DATE, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

		assertThat(priceCount(BASE_DATE)).isZero();
		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("error_type", "VALIDATION");
	}

	@Test
	@DisplayName("직전 거래일 비교 건수의 90% 이상이면 저장하고 검사 불가를 남기지 않는다")
	void storesWhenCountAtLeastNinetyPercentOfPrevious() {
		insertSuccessHistory(BatchJob.KRX_DAILY, PREVIOUS, 100);
		given(BASE_DATE, rows(BASE_DATE, 90));

		assertThat(collect(BASE_DATE, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.SUCCESS);

		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE).get("error_message")).isNull();
	}

	@Test
	@DisplayName("거래일인데 0건이면 저장하지 않고 ② 데이터 미반영으로 기록한다")
	void recordsNotReflectedWhenEmpty() {
		given(BASE_DATE, List.of());

		assertThat(collect(BASE_DATE, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("error_type", "NOT_REFLECTED");
	}

	@Test
	@DisplayName("호출 실패는 그 유형(①·③)으로 FAILED를 남긴다")
	void recordsCallFailureType() {
		when(client.fetch(BASE_DATE))
			.thenThrow(new KrxCallException(BatchErrorType.AUTH_REQUEST, "KRX 오류 응답 status=401", null));

		assertThat(collect(BASE_DATE, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

		assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("error_type", "AUTH_REQUEST");
	}

	@Test
	@DisplayName("같은 기준일을 다시 실행해도 시세 행이 늘지 않고 새 값으로 바뀐다")
	void rerunDoesNotDuplicatePriceRows() {
		given(BASE_DATE, rows(BASE_DATE, 3));
		collect(BASE_DATE, BatchJob.KRX_DAILY);
		List<Map<String, String>> again = rows(BASE_DATE, 3);
		again.get(0).put("TDD_CLSPRC", "12345");
		given(BASE_DATE, again);

		collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(priceCount(BASE_DATE)).isEqualTo(3);
		assertThat(jdbc.queryForObject(
			"SELECT close_price FROM etf_price_daily WHERE ticker = '991000' AND base_date = ?", Long.class,
			BASE_DATE)).isEqualTo(12345L);
	}

	@Test
	@DisplayName("KRX 목록에 처음 나온 종목은 준비 테이블에 상장 상태로 추가되고 시세 행도 저장되며, 공개 테이블에는 쓰지 않는다")
	void addsNewListingToStagingWithItsPrice() {
		given(BASE_DATE, rows(BASE_DATE, 1));

		collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(jdbc.queryForMap(
			"SELECT name, index_name_krx, listing_status FROM etf_staging WHERE ticker = '991000'"))
			.containsEntry("name", "가짜ETF 991000").containsEntry("index_name_krx", "가짜 지수")
			.containsEntry("listing_status", "LISTED");
		assertThat(priceCount(BASE_DATE, "991000")).isOne();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf WHERE ticker = '991000'", Integer.class)).isZero();
	}

	@Test
	@DisplayName("KRX_DAILY는 종목명·KRX 기초지수명이 바뀐 종목만 준비 테이블을 갱신하고 분류를 다시 계산한다")
	void updatesNamesAndReclassifiesOnlyChangedTickers() {
		insertStaging("991000", "옛 이름", "가짜 지수");
		insertStaging("991001", "가짜ETF 991001", "옛 지수");
		insertStaging("991002", "가짜ETF 991002", "가짜 지수");
		given(BASE_DATE, rows(BASE_DATE, 3));

		collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(stagingName("991000")).isEqualTo("가짜ETF 991000");
		assertThat(jdbc.queryForObject("SELECT index_name_krx FROM etf_staging WHERE ticker = '991001'",
			String.class)).isEqualTo("가짜 지수");
		verify(baseAttributeService).reclassify("991000");
		verify(baseAttributeService).reclassify("991001");
		verify(baseAttributeService, never()).reclassify("991002");
	}

	@Test
	@DisplayName("KRX_BACKFILL은 시세 행만 저장하고 준비 테이블 이름·분류를 바꾸지 않으며 처음 보이는 종목을 추가하지 않는다")
	void backfillKeepsStagingNamesAndSkipsNewTickers() {
		insertStaging("991000", "현재 이름", "가짜 지수");
		given(BASE_DATE, rows(BASE_DATE, 2));

		assertThat(collect(BASE_DATE, BatchJob.KRX_BACKFILL)).isEqualTo(BatchStatus.SUCCESS);

		assertThat(stagingName("991000")).isEqualTo("현재 이름");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_staging WHERE ticker = '991001'", Integer.class))
			.isZero();
		assertThat(priceCount(BASE_DATE)).isEqualTo(2);
		verify(baseAttributeService, never()).reclassify(anyString());
		assertThat(history(BatchJob.KRX_BACKFILL, BASE_DATE)).containsEntry("status", "SUCCESS");
	}

	@Test
	@DisplayName("다시 실행해도 다른 기준일의 시세 행은 그대로다")
	void rerunKeepsOtherBaseDates() {
		given(PREVIOUS, rows(PREVIOUS, 3));
		collect(PREVIOUS, BatchJob.KRX_BACKFILL);
		given(BASE_DATE, rows(BASE_DATE, 3));
		collect(BASE_DATE, BatchJob.KRX_DAILY);

		collect(BASE_DATE, BatchJob.KRX_DAILY);

		assertThat(priceCount(PREVIOUS)).isEqualTo(3);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("저장 중 오류가 나면 그 기준일의 시세 행과 준비 테이블 변경이 하나도 남지 않고 이력은 FAILED다")
	void rollsBackWholeBaseDateWhenSaveFails(CapturedOutput output) {
		try {
			insertStaging("991000", "옛 이름", "가짜 지수");
			doThrow(new IllegalStateException("가짜 원본 값 991000")).when(baseAttributeService).reclassify("991000");
			List<Map<String, String>> rows = rows(BASE_DATE, 200);
			rows.get(5).put("TDD_CLSPRC", "0");
			given(BASE_DATE, rows);

			assertThat(collect(BASE_DATE, BatchJob.KRX_DAILY)).isEqualTo(BatchStatus.FAILED);

			assertThat(priceCount(BASE_DATE)).isZero();
			assertThat(stagingName("991000")).isEqualTo("옛 이름");
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_staging WHERE ticker LIKE '991%'",
				Integer.class)).isOne();
			assertThat(history(BatchJob.KRX_DAILY, BASE_DATE)).containsEntry("status", "FAILED");
			assertThat(failedItems(BatchJob.KRX_DAILY, BASE_DATE)).isEmpty();
			// 저장 예외의 메시지(DB가 넣은 원본 값일 수 있다)는 로그에 남지 않는다
			assertThat(output).contains("cause=IllegalStateException").doesNotContain("가짜 원본 값");
		} finally {
			jdbc.update("DELETE FROM etf_price_daily WHERE base_date = ?", BASE_DATE);
			jdbc.update("DELETE FROM etf_staging WHERE ticker BETWEEN '991000' AND '991199'");
			jdbc.update("DELETE FROM batch_failed_item WHERE base_date = ?", BASE_DATE);
			jdbc.update("DELETE FROM batch_run_log WHERE base_date = ?", BASE_DATE);
		}
	}

	private BatchStatus collect(LocalDate baseDate, BatchJob job) {
		return service.collect(new BatchRunContext(logService), baseDate, job);
	}

	private void given(LocalDate baseDate, List<Map<String, String>> rows) {
		when(client.fetch(baseDate)).thenReturn(rows);
	}

	/** 가짜 KRX 행 {@code count}개. 종목코드는 991000부터다 */
	static List<Map<String, String>> rows(LocalDate baseDate, int count) {
		List<Map<String, String>> rows = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			Map<String, String> row = KrxDayValidatorTest.row("991%03d".formatted(i));
			row.put("BAS_DD", baseDate.format(DateTimeFormatter.BASIC_ISO_DATE));
			rows.add(row);
		}
		return rows;
	}

	private void insertStaging(String ticker, String name, String indexName) {
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, index_name_krx, listing_status, created_at, updated_at)
			VALUES (?, ?, ?, 'LISTED', '2099-03-01 00:00:00', '2099-03-01 00:00:00')
			""", ticker, name, indexName);
	}

	private void insertSuccessHistory(BatchJob job, LocalDate baseDate, int totalCount) {
		jdbc.update("""
			INSERT INTO batch_run_log (job_name, base_date, status, total_count, success_count, fail_count,
				retry_count, started_at, heartbeat_at, finished_at)
			VALUES (?, ?, 'SUCCESS', ?, ?, 0, 0, '2099-03-10 23:30:00', '2099-03-10 23:30:00', '2099-03-10 23:31:00')
			""", job.name(), baseDate, totalCount, totalCount);
	}

	private String stagingName(String ticker) {
		return jdbc.queryForObject("SELECT name FROM etf_staging WHERE ticker = ?", String.class, ticker);
	}

	private int priceCount(LocalDate baseDate) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE base_date = ?", Integer.class,
			baseDate);
	}

	private int priceCount(LocalDate baseDate, String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_price_daily WHERE base_date = ? AND ticker = ?",
			Integer.class, baseDate, ticker);
	}

	private Map<String, Object> history(BatchJob job, LocalDate baseDate) {
		return jdbc.queryForMap("""
			SELECT status, total_count, success_count, fail_count, unidentified_count, error_type, error_message
			FROM batch_run_log WHERE job_name = ? AND base_date = ?
			""", job.name(), baseDate);
	}

	private List<String> failedItems(BatchJob job, LocalDate baseDate) {
		return jdbc.queryForList("""
			SELECT CONCAT(ticker, ':', error_type) FROM batch_failed_item WHERE job_name = ? AND base_date = ?
			""", String.class, job.name(), baseDate);
	}
}
