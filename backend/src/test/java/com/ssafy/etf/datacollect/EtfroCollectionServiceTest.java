package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * ETFro 상품 정보 수집 한 번 (Issue #216, data-pipeline.md ETFro 종목 실패·재시도·호출 간격). ETFro는 가짜 클라이언트로 대신하고, 이력·실패 종목·준비
 * 테이블은 실제 DB에 남긴다. 종목코드와 응답은 가짜 값이다.
 */
@DbTest
@ExtendWith(OutputCaptureExtension.class)
@Import({EtfroCollectionService.class, EtfroProductStore.class, EtfBaseAttributeService.class,
	BatchRunLogService.class, EtfroCollectionServiceTest.Config.class})
class EtfroCollectionServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-11T23:30:00Z");
	private static final LocalDate TARGET_DATE = LocalDate.of(2026, 12, 11);

	@Autowired
	private EtfroCollectionService service;
	@Autowired
	private BatchRunLogService logService;
	@Autowired
	private FakeEtfroClient client;
	@Autowired
	private RecordingSleeper sleeper;
	@MockitoSpyBean
	private EtfroProductStore store;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}

		@Bean
		FakeEtfroClient fakeEtfroClient() {
			return new FakeEtfroClient();
		}

		@Bean
		RecordingSleeper recordingSleeper() {
			return new RecordingSleeper();
		}

		@Bean
		EtfroProperties etfroProperties() {
			return new EtfroProperties("https://etfro.test", Duration.ofMillis(200));
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		client.reset();
		sleeper.reset();
	}

	@Test
	@DisplayName("모든 종목을 받으면 SUCCESS이고, 종목 호출 사이에 200ms를 기다린다")
	void collectsAllTickersWithCallInterval() {
		insertTargets(3);

		BatchStatus status = collect();

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		assertThat(client.calls).containsExactly(ticker(1), ticker(2), ticker(3));
		assertThat(sleeper.sleeps).containsExactly(Duration.ofMillis(200), Duration.ofMillis(200));
		assertThat(runLog()).containsEntry("status", "SUCCESS").containsEntry("total_count", 3)
			.containsEntry("success_count", 3).containsEntry("fail_count", 0);
		assertThat(lastSuccess(ticker(3))).isEqualTo(TARGET_DATE);
	}

	@Test
	@DisplayName("상장폐지 종목은 호출하지 않는다")
	void skipsDelistedTickers() {
		insertTargets(2);
		jdbc.update("UPDATE etf_staging SET listing_status = 'DELISTED' WHERE ticker = ?", ticker(2));

		collect();

		assertThat(client.calls).containsExactly(ticker(1));
	}

	@Test
	@DisplayName("한 종목 저장이 실패해도 다른 종목은 저장되고, 실패 종목은 ④로 남는다")
	void keepsSavingOtherTickersWhenOneSaveFails() {
		insertTargets(3);
		doThrow(new IllegalStateException("가짜 저장 실패")).when(store).save(eq(ticker(2)), any(), any(), any());

		collect();

		assertThat(lastSuccess(ticker(1))).isEqualTo(TARGET_DATE);
		assertThat(lastSuccess(ticker(3))).isEqualTo(TARGET_DATE);
		assertThat(failedItems()).containsExactly(Map.entry(ticker(2), "VALIDATION"));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(ints = {400, 401, 403})
	@DisplayName("③ 인증·요청 오류가 나면 재시도 없이 바로 멈추고 실패 종목에 넣지 않으며 작업을 FAILED로 남긴다")
	void stopsWithoutRetryOnAuthRequestError(int status) {
		insertTargets(3);
		client.fail(ticker(2), Kind.AUTH_REQUEST, "ETFro 응답 상태 " + status);

		BatchStatus result = collect();

		assertThat(result).isEqualTo(BatchStatus.FAILED);
		assertThat(client.calls).containsExactly(ticker(1), ticker(2));
		assertThat(failedItems()).isEmpty();
		assertThat(runLog()).containsEntry("status", "FAILED").containsEntry("error_type", "AUTH_REQUEST");
	}

	@Test
	@DisplayName("③으로 FAILED가 된 뒤 수동 갱신하면 이미 저장한 종목과 ④ 종목은 빼고 ③ 종목·미호출 종목·①② 종목을 모두 호출한다")
	void resumesAfterAuthRequestFailure() {
		insertTargets(6);
		client.fail(ticker(2), Kind.TRANSIENT, "ETFro 응답 상태 503", 4);
		client.respond(ticker(3), "{\"code\": \"999999\", \"as_of\": 20261211}");
		client.fail(ticker(4), Kind.AUTH_REQUEST, "ETFro 응답 상태 401");
		collect();
		client.calls.clear();

		BatchStatus result = collect();

		assertThat(client.calls).containsExactly(ticker(2), ticker(4), ticker(5), ticker(6));
		assertThat(result).isEqualTo(BatchStatus.PARTIAL);
	}

	@Test
	@DisplayName("수동 갱신 뒤 나머지가 모두 성공해도 그 목표 거래일에 남은 ④ 종목이 1%를 넘으면 SUCCESS가 아니다")
	void staysPartialWhenRemainingValidationFailuresExceedOnePercent() {
		insertTargets(100);
		client.respond(ticker(1), "{\"code\": \"999999\", \"as_of\": 20261211}");
		client.respond(ticker(2), "{\"as_of\": 20261211}");
		client.fail(ticker(3), Kind.AUTH_REQUEST, "ETFro 응답 상태 403");
		collect();

		BatchStatus result = collect();

		assertThat(result).isEqualTo(BatchStatus.PARTIAL);
		assertThat(runLog()).containsEntry("fail_count", 2).containsEntry("error_type", "PARTIAL_FAILURE");
	}

	@Test
	@DisplayName("④ 종목만으로 1%를 넘은 목표 거래일에는 다시 실행해도 ④ 종목을 호출하지 않고 PARTIAL로 남는다")
	void doesNotRecallValidationFailures() {
		insertTargets(3);
		client.respond(ticker(2), "{\"code\": \"999999\", \"as_of\": 20261211}");
		assertThat(collect()).isEqualTo(BatchStatus.PARTIAL);
		client.calls.clear();

		BatchStatus result = collect();

		assertThat(client.calls).isEmpty();
		assertThat(result).isEqualTo(BatchStatus.PARTIAL);
		assertThat(failedItems()).containsExactly(Map.entry(ticker(2), "VALIDATION"));
	}

	@Test
	@DisplayName("실패 종목이 대상의 1% 이하면 SUCCESS이고, 실패 종목의 준비 테이블 데이터는 마지막 성공 값 그대로다")
	void succeedsWithinOnePercentAndKeepsLastData() {
		insertTargets(100);
		jdbc.update("INSERT INTO etf_fee_staging (ticker, total_fee) VALUES (?, 0.25)", ticker(7));
		client.fail(ticker(7), Kind.TRANSIENT, "ETFro 응답 상태 500", 4);

		BatchStatus result = collect();

		assertThat(result).isEqualTo(BatchStatus.SUCCESS);
		assertThat(failedItems()).containsExactly(Map.entry(ticker(7), "TRANSIENT_CALL"));
		assertThat(jdbc.queryForObject("SELECT total_fee FROM etf_fee_staging WHERE ticker = ?", String.class,
			ticker(7))).isEqualTo("0.250000");
		assertThat(count("etf_fee_staging", ticker(8))).isEqualTo(1);
		assertThat(count("etf_fee_staging", ticker(9))).isEqualTo(1);
		assertThat(lastSuccess(ticker(7))).isNull();
	}

	@Test
	@DisplayName("실패 종목이 1%를 넘으면 PARTIAL이고, 다시 실행하면 ①·② 종목만 호출하고 성공한 종목은 실패 종목에서 지운다")
	void retriesOnlyTransientAndNotReflectedTickersAfterPartial() {
		insertTargets(4);
		client.fail(ticker(1), Kind.TRANSIENT, "ETFro 응답 상태 500", 4);
		client.respond(ticker(2), "{\"code\": \"900002\", \"as_of\": 20261210}");
		client.respond(ticker(3), "{\"code\": \"999999\", \"as_of\": 20261211}");
		assertThat(collect()).isEqualTo(BatchStatus.PARTIAL);
		client.calls.clear();

		collect();

		assertThat(client.calls).containsExactly(ticker(1), ticker(2));
		assertThat(failedItems()).containsExactly(Map.entry(ticker(3), "VALIDATION"));
	}

	@Test
	@DisplayName("as_of가 목표 거래일이 아니면 ②, 응답 종목코드가 없거나 요청과 다르면 ④로 기록하고 저장하지 않는다")
	void recordsAsOfMismatchAsNotReflectedAndCodeMismatchAsValidation() {
		insertTargets(4);
		client.respond(ticker(1), "{\"code\": \"900001\", \"as_of\": 20261210}");
		client.respond(ticker(2), "{\"code\": \"900002\", \"as_of\": 20261214}");
		client.respond(ticker(3), "{\"code\": \"999999\", \"as_of\": 20261211}");
		client.respond(ticker(4), "{\"as_of\": 20261211}");

		collect();

		assertThat(failedItems()).containsExactly(Map.entry(ticker(1), "NOT_REFLECTED"),
			Map.entry(ticker(2), "NOT_REFLECTED"), Map.entry(ticker(3), "VALIDATION"),
			Map.entry(ticker(4), "VALIDATION"));
		verify(store, never()).save(any(), any(), any(), any());
	}

	@Test
	@DisplayName("ETFro에 없는 종목(404)은 ② 데이터 미반영으로 기록한다")
	void recordsNotFoundAsNotReflected() {
		insertTargets(1);
		client.fail(ticker(1), Kind.NOT_FOUND, "ETFro 응답 상태 404");

		collect();

		assertThat(client.calls).containsExactly(ticker(1));
		assertThat(failedItems()).containsExactly(Map.entry(ticker(1), "NOT_REFLECTED"));
	}

	@Test
	@DisplayName("429를 받으면 간격을 늘려 다시 호출하고, 성공하면 저장한다")
	void retriesWithGrowingIntervalOnRateLimit() {
		insertTargets(1);
		client.fail(ticker(1), Kind.RATE_LIMITED, "ETFro 응답 상태 429", 2);

		collect();

		assertThat(client.calls).containsExactly(ticker(1), ticker(1), ticker(1));
		assertThat(sleeper.sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
		assertThat(lastSuccess(ticker(1))).isEqualTo(TARGET_DATE);
	}

	@Test
	@DisplayName("일시적 호출 실패는 3회 재시도한 뒤에도 실패하면 ①로 기록한다")
	void recordsTransientFailureAfterThreeRetries() {
		insertTargets(1);
		client.fail(ticker(1), Kind.TRANSIENT, "ETFro 응답 상태 503", 4);

		collect();

		assertThat(client.calls).hasSize(4);
		assertThat(sleeper.sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4));
		assertThat(failedItems()).containsExactly(Map.entry(ticker(1), "TRANSIENT_CALL"));
	}

	@Test
	@DisplayName("구성종목이 빈 배열이거나 필드가 없어도 실패 종목에 들어가지 않고, 두 경우의 종목 수만 로그에 따로 남는다")
	void logsEmptyAndMissingHoldingCountsWithoutTickerOrValues(CapturedOutput output) {
		insertTargets(3);
		client.respond(ticker(1),
			"{\"code\": \"900001\", \"as_of\": 20261211, \"holdings\": {\"items\": [], \"top\": []}}");
		client.respond(ticker(2), "{\"code\": \"900002\", \"as_of\": 20261211}");
		client.respond(ticker(3), "{\"code\": \"900003\", \"as_of\": 20261211, \"holdings\": {\"items\": "
			+ "[{\"rank\": 1, \"name\": \"가짜전자\", \"weight_pct\": 12.34}], \"top\": []}}");

		collect();

		assertThat(failedItems()).isEmpty();
		assertThat(count("etf_holding_staging", ticker(1))).isZero();
		String line = output.getAll()
			.lines()
			.filter(l -> l.contains("ETFro 구성종목 응답"))
			.findFirst()
			.orElseThrow();
		assertThat(line).contains("전체 구성종목 빈 배열=1", "전체 구성종목 필드 없음=1", "상위 구성종목 빈 배열=2",
			"상위 구성종목 필드 없음=1");
		assertThat(line).doesNotContain("9000").doesNotContain("가짜전자").doesNotContain("12.34");
	}

	@Test
	@DisplayName("ETFRO_DAILY가 이미 SUCCESS인 목표 거래일은 호출하지 않는다")
	void skipsTargetDateAlreadySucceeded() {
		insertTargets(2);
		collect();
		jdbc.update("UPDATE etf_staging SET etfro_last_success_date = NULL");
		client.calls.clear();

		BatchStatus result = collect();

		assertThat(result).isEqualTo(BatchStatus.SUCCESS);
		assertThat(client.calls).isEmpty();
	}

	private BatchStatus collect() {
		return service.collect(new BatchRunContext(logService), TARGET_DATE);
	}

	private static String ticker(int number) {
		return String.valueOf(900_000 + number);
	}

	private void insertTargets(int count) {
		LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 0, 0);
		List<Object[]> rows = new ArrayList<>();
		for (int number = 1; number <= count; number++) {
			rows.add(new Object[] {ticker(number), createdAt, createdAt});
		}
		// 공개 etf 행은 넣지 않는다. 공개 전 신규 상장 종목처럼 준비 테이블에만 있어도 수집·스냅샷 저장이 되어야 한다(V14)
		jdbc.batchUpdate("INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, '가짜 ETF', 'LISTED', ?, ?)", rows);
	}

	private Map<String, Object> runLog() {
		return jdbc.queryForMap("SELECT * FROM batch_run_log WHERE job_name = 'ETFRO_DAILY' AND base_date = ?",
			TARGET_DATE);
	}

	private List<Map.Entry<String, String>> failedItems() {
		return jdbc.query("SELECT ticker, error_type FROM batch_failed_item WHERE job_name = 'ETFRO_DAILY' "
			+ "AND base_date = ? ORDER BY ticker", (rs, i) -> Map.entry(rs.getString(1), rs.getString(2)), TARGET_DATE);
	}

	private LocalDate lastSuccess(String ticker) {
		return jdbc.queryForObject("SELECT etfro_last_success_date FROM etf_staging WHERE ticker = ?", LocalDate.class,
			ticker);
	}

	private int count(String table, String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE ticker = ?", Integer.class, ticker);
	}

	/** 종목마다 정한 응답을 차례로 돌려준다. 정하지 않았으면 목표 거래일의 정상 응답이다 */
	static final class FakeEtfroClient implements EtfroClient {

		private final Map<String, Deque<Object>> responses = new HashMap<>();
		final List<String> calls = new ArrayList<>();

		void reset() {
			responses.clear();
			calls.clear();
		}

		void respond(String ticker, String body) {
			responses.computeIfAbsent(ticker, k -> new ArrayDeque<>()).add(body);
		}

		void fail(String ticker, Kind kind, String message) {
			fail(ticker, kind, message, 1);
		}

		void fail(String ticker, Kind kind, String message, int times) {
			for (int i = 0; i < times; i++) {
				responses.computeIfAbsent(ticker, k -> new ArrayDeque<>())
					.add(new EtfroCallException(kind, message, null));
			}
		}

		@Override
		public String fetch(String ticker) {
			calls.add(ticker);
			Deque<Object> queue = responses.get(ticker);
			Object next = queue == null || queue.isEmpty() ? null : queue.poll();
			if (next instanceof EtfroCallException e) {
				throw e;
			}
			return next != null ? (String)next : "{\"code\": \"" + ticker + "\", \"as_of\": 20261211}";
		}
	}

	static final class RecordingSleeper implements Sleeper {

		final List<Duration> sleeps = new ArrayList<>();

		void reset() {
			sleeps.clear();
		}

		@Override
		public void sleep(Duration duration) {
			sleeps.add(duration);
		}
	}
}
