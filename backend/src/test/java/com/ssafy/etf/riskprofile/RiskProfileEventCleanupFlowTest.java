package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 보관 기간(90일)이 지난 지표 이벤트를 정리한다 (MVP-T11 보충, Issue #166).
 */
@DbTest
@Import({RiskProfileEventService.class, RiskProfileEventWriteLimiter.class, RiskProfileMetricsService.class,
	RiskProfileEventCleanupFlowTest.Config.class})
class RiskProfileEventCleanupFlowTest {

	/** 한국 시각 2026-12-10 09:00 */
	private static final Instant NOW = Instant.parse("2026-12-10T00:00:00Z");
	private static final Duration RETENTION = Duration.ofDays(90);
	private static final String ATTEMPT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final String IP = "203.0.113.10";

	@Autowired
	private RiskProfileEventService riskProfileEventService;
	@Autowired
	private RiskProfileMetricsService riskProfileMetricsService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("기록한 지 90일이 지난 이벤트는 정리 뒤 없다(딱 90일이어도 지운다)")
	void deletesEventsOlderThan90Days() {
		long older = insert("share_view", NOW.minus(RETENTION).minusSeconds(1));
		long exactly90Days = insert("share_click", NOW.minus(RETENTION));

		riskProfileEventService.cleanUpEvents();

		assertThat(ids()).doesNotContain(older, exactly90Days);
	}

	@Test
	@DisplayName("기록한 지 90일이 안 된 이벤트는 남는다")
	void keepsEventsWithin90Days() {
		long fresh = insert("share_view", NOW.minus(RETENTION).plusSeconds(1));
		long today = insert("test_start", NOW);

		riskProfileEventService.cleanUpEvents();

		assertThat(ids()).containsExactly(fresh, today);
	}

	@Test
	@DisplayName("지울 행이 한 번에 지우는 건수보다 많아도 모두 지운다")
	void deletesAllInBatches() {
		for (int i = 0; i < 5; i++) {
			insert("share_view", NOW.minus(RETENTION).minusSeconds(i));
		}

		riskProfileEventService.cleanUpEvents(2);

		assertThat(ids()).isEmpty();
	}

	@Test
	@DisplayName("보관 기간 안의 테스트 완료율과 공유 전환율은 정리 전과 후가 같다")
	void metricsWithinRetentionUnchanged() {
		insertTestStart("home", null, NOW.minus(Duration.ofDays(100)));
		insert("share_view", NOW.minus(Duration.ofDays(100)));
		insertTestStart("home", null, NOW.minus(Duration.ofDays(10)));
		insertTestStart("share", "share", NOW.minus(Duration.ofDays(3)));
		insert("result_reached", NOW.minus(Duration.ofDays(3)));
		insertShareView("share", NOW.minus(Duration.ofDays(5)));
		insertShareView("copy", NOW.minus(Duration.ofDays(1)));
		LocalDate today = LocalDate.of(2026, 12, 10);
		RiskProfileMetricsResponse before = riskProfileMetricsService.calculate(today.minusDays(60), today);

		riskProfileEventService.cleanUpEvents();

		assertThat(riskProfileMetricsService.calculate(today.minusDays(60), today)).isEqualTo(before);
		assertThat(before.completion().startCount()).isEqualTo(2);
	}

	@Test
	@DisplayName("시도 ID가 있는 시작·결과 도달은 90일이 지나도 지우지 않는다")
	void keepsAttemptEventsAfter90Days() {
		Instant startedAt = NOW.minus(RETENTION).minus(Duration.ofDays(1));
		insertAttemptEvent("test_start", ATTEMPT_ID, startedAt);
		insertAttemptEvent("result_reached", ATTEMPT_ID, startedAt.plus(Duration.ofMinutes(2)));

		riskProfileEventService.cleanUpEvents();

		assertThat(ids()).hasSize(2);
	}

	@Test
	@DisplayName("시작 뒤 90일이 지나 정리한 시도의 시작·결과 도달을 다시 보내도 새로 남지 않고 현재 기간 집계가 같다(시작과 제출 시각이 달라도)")
	void resendAfterCleanUpDoesNotChangeMetrics() {
		Instant startedAt = NOW.minus(RETENTION).minus(Duration.ofMinutes(1));
		Instant submittedAt = startedAt.plus(Duration.ofMinutes(2));
		insertAttemptEvent("test_start", ATTEMPT_ID, startedAt);
		insertResponseLog(ATTEMPT_ID, submittedAt);
		insertAttemptEvent("result_reached", ATTEMPT_ID, submittedAt);
		riskProfileEventService.cleanUpEvents();
		LocalDate today = LocalDate.of(2026, 12, 10);
		RiskProfileMetricsResponse before = riskProfileMetricsService.calculate(today.minusDays(60), today);

		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "share", "share"), IP);
		riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID), IP);

		assertThat(ids()).hasSize(2);
		assertThat(riskProfileMetricsService.calculate(today.minusDays(60), today)).isEqualTo(before);
	}

	@Test
	@DisplayName("제출 없이 이탈한 시도의 시작은 90일이 지나 정리한 뒤 다시 보내도 새로 남지 않는다")
	void resendOfAbandonedAttemptAfterCleanUpIsIgnored() {
		Instant startedAt = NOW.minus(RETENTION).minus(Duration.ofDays(1));
		insertAttemptEvent("test_start", ATTEMPT_ID, startedAt);
		riskProfileEventService.cleanUpEvents();

		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "home", null), IP);

		assertThat(jdbc.queryForList("SELECT created_at FROM event_log", LocalDateTime.class))
			.containsExactly(utc(startedAt));
	}

	@Test
	@DisplayName("정리 뒤에도 새 시도의 첫 시작은 남는다")
	void newAttemptStartIsStoredAfterCleanUp() {
		insertAttemptEvent("test_start", ATTEMPT_ID, NOW.minus(RETENTION).minus(Duration.ofDays(1)));
		riskProfileEventService.cleanUpEvents();

		riskProfileEventService.record(
			RiskProfileEvent.testStart("7a2d3b5f-9c8e-4d4b-8f3a-2b3c4d5e6f7a", "home", null), IP);

		assertThat(ids()).hasSize(2);
	}

	private void insertAttemptEvent(String eventType, String attemptId, Instant createdAt) {
		jdbc.update("INSERT INTO event_log (event_type, attempt_id, entry_path, created_at) VALUES (?, ?, ?, ?)",
			eventType, attemptId, "test_start".equals(eventType) ? "home" : null, utc(createdAt));
	}

	private void insertResponseLog(String attemptId, Instant createdAt) {
		jdbc.update("INSERT INTO risk_profile_response_log (attempt_id, answers, profile_type, investment_period, "
			+ "interest_topic, risk_limit, question_version, entry_path, created_at) "
			+ "VALUES (?, '{}', 'S-M-I', '1년 안', '반도체', 4, 1, 'home', ?)", attemptId, utc(createdAt));
	}

	private long insert(String eventType, Instant createdAt) {
		jdbc.update("INSERT INTO event_log (event_type, created_at) VALUES (?, ?)", eventType,
			utc(createdAt));
		return lastId();
	}

	private void insertTestStart(String entryPath, String channel, Instant createdAt) {
		jdbc.update("INSERT INTO event_log (event_type, entry_path, ref, created_at) VALUES ('test_start', ?, ?, ?)",
			entryPath, channel, utc(createdAt));
	}

	private void insertShareView(String channel, Instant createdAt) {
		jdbc.update("INSERT INTO event_log (event_type, ref, created_at) VALUES ('share_view', ?, ?)", channel,
			utc(createdAt));
	}

	/** 이벤트 시각은 UTC로 저장한다(서비스와 같게) */
	private static LocalDateTime utc(Instant instant) {
		return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

	private long lastId() {
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private List<Long> ids() {
		return jdbc.queryForList("SELECT id FROM event_log ORDER BY id", Long.class);
	}

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}
	}
}
