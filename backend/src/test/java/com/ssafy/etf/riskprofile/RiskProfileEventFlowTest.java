package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 지표 이벤트 기록을 실제 테이블로 확인한다 (MVP-T11, Issue #150).
 */
@DbTest
@TestPropertySource(properties = "etf.risk-profile.event.write-limit-per-minute=60")
@Import({RiskProfileEventService.class, RiskProfileEventWriteLimiter.class, RiskProfileEventFlowTest.Config.class})
class RiskProfileEventFlowTest {

	private static final Instant NOW = Instant.parse("2026-12-10T00:00:00Z");
	private static final String ATTEMPT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	/** 쓰기 한도는 컨텍스트에 남으니 테스트마다 다른 요청자 IP를 쓴다 */
	private static final AtomicInteger IPS = new AtomicInteger();

	@Autowired
	private RiskProfileEventService riskProfileEventService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;
	private final String ip = "198.51.100." + IPS.incrementAndGet();

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("테스트 시작은 시도 ID·진입 경로·유입 채널을 담아 한 행 남는다")
	void testStart() {
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "share", "copy"), ip);

		assertThat(rows()).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("event_type", "test_start")
			.containsEntry("attempt_id", ATTEMPT_ID)
			.containsEntry("entry_path", "share")
			.containsEntry("ref", "copy")
			.containsEntry("share_channel", null)
			.containsEntry("etf_ticker", null));
	}

	@Test
	@DisplayName("같은 시도의 시작을 두 번 보내도 행은 하나이고 두 번째도 성공한다")
	void testStartTwice() {
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "home", null), ip);
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "home", null), ip);

		assertThat(rows()).hasSize(1);
	}

	@Test
	@DisplayName("공유 클릭의 공유 방식은 share_channel에 들어가고 시도 ID 없이 여러 번 남는다")
	void shareClickRepeats() {
		riskProfileEventService.record(RiskProfileEvent.shareClick("share"), ip);
		riskProfileEventService.record(RiskProfileEvent.shareClick("copy"), ip);

		assertThat(rows()).extracting(row -> row.get("share_channel")).containsExactly("share", "copy");
		assertThat(rows()).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "share_click")
			.containsEntry("attempt_id", null)
			.containsEntry("ref", null));
	}

	@Test
	@DisplayName("공유 화면 조회는 유입 채널을 담고, 유입 채널이 없어도 시도 ID 없이 여러 번 남는다")
	void shareViewRepeats() {
		riskProfileEventService.record(RiskProfileEvent.shareView("share"), ip);
		riskProfileEventService.record(RiskProfileEvent.shareView(null), ip);

		assertThat(rows()).extracting(row -> row.get("ref")).containsExactly("share", null);
		assertThat(rows()).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "share_view")
			.containsEntry("attempt_id", null));
	}

	@Test
	@DisplayName("기록 시각은 서버 시계다")
	void createdAtIsServerClock() {
		riskProfileEventService.record(RiskProfileEvent.shareView(null), ip);

		assertThat(jdbc.queryForObject("SELECT created_at FROM event_log", LocalDateTime.class))
			.isEqualTo(LocalDateTime.of(2026, 12, 10, 0, 0));
	}

	@Test
	@DisplayName("제출한 시도의 결과 도달은 한 행 남고, 다시 보내도 늘지 않는다")
	void resultReachedOfSubmittedAttempt() {
		insertResponseLog(ATTEMPT_ID);

		riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID), ip);
		riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID), ip);

		assertThat(rows()).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("event_type", "result_reached")
			.containsEntry("attempt_id", ATTEMPT_ID));
	}

	@Test
	@DisplayName("제출하지 않은 시도의 결과 도달은 INVALID_INPUT이고 남지 않는다")
	void resultReachedOfUnsubmittedAttempt() {
		assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID), ip))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		assertThat(rows()).isEmpty();
	}

	@Test
	@DisplayName("있는 종목코드의 ETF 후보 클릭은 시도 ID 없이 여러 번 남는다")
	void candidateClickRepeats() {
		insertEtf("0091P0");

		riskProfileEventService.record(RiskProfileEvent.candidateClick("0091P0"), ip);
		riskProfileEventService.record(RiskProfileEvent.candidateClick("0091P0"), ip);

		assertThat(rows()).hasSize(2).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "candidate_click")
			.containsEntry("etf_ticker", "0091P0")
			.containsEntry("attempt_id", null));
	}

	@Test
	@DisplayName("없는 종목코드의 ETF 후보 클릭은 INVALID_INPUT이고 남지 않는다")
	void candidateClickOfUnknownTicker() {
		assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.candidateClick("000000"), ip))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		assertThat(rows()).isEmpty();
	}

	@Test
	@DisplayName("같은 요청자가 1분에 61건을 보내면 60건만 남고, 다른 요청자는 그대로 남는다")
	void overLimitEventsAreNotStored() {
		for (int i = 0; i < 61; i++) {
			riskProfileEventService.record(RiskProfileEvent.shareClick("share"), ip);
		}
		riskProfileEventService.record(RiskProfileEvent.shareClick("copy"), "203.0.113.20");

		assertThat(rows()).hasSize(61);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM event_log WHERE share_channel = 'share'", Long.class))
			.isEqualTo(60L);
	}

	@Test
	@DisplayName("같은 요청자의 같은 유입 채널 공유 화면 조회를 10초 안에 다시 보내면 한 행만 남는다")
	void repeatedShareViewIsStoredOnce() {
		riskProfileEventService.record(RiskProfileEvent.shareView("share"), ip);
		riskProfileEventService.record(RiskProfileEvent.shareView("share"), ip);

		assertThat(rows()).hasSize(1);
	}

	@Test
	@DisplayName("INVALID_INPUT으로 거절한 이벤트는 쓰기 한도를 쓰지 않는다")
	void rejectedEventsDoNotUseLimit() {
		for (int i = 0; i < 60; i++) {
			assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.candidateClick("000000"), ip))
				.isInstanceOf(BusinessException.class);
		}

		riskProfileEventService.record(RiskProfileEvent.shareClick("share"), ip);

		assertThat(rows()).hasSize(1);
	}

	@Test
	@DisplayName("쓰기 한도를 넘은 요청자라도 제출하지 않은 시도의 결과 도달은 INVALID_INPUT이다")
	void validatesEvenOverLimit() {
		for (int i = 0; i < 60; i++) {
			riskProfileEventService.record(RiskProfileEvent.shareClick("share"), ip);
		}

		assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID), ip))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
	}

	private List<Map<String, Object>> rows() {
		return jdbc.queryForList("SELECT event_type, attempt_id, entry_path, ref, share_channel, etf_ticker "
			+ "FROM event_log ORDER BY id");
	}

	private void insertResponseLog(String attemptId) {
		jdbc.update("INSERT INTO risk_profile_response_log (attempt_id, answers, profile_type, investment_period, "
			+ "interest_topic, risk_limit, question_version, entry_path, created_at) "
			+ "VALUES (?, '{}', 'S-M-I', '1년 안', '반도체', 4, 1, 'home', ?)", attemptId, Timestamp.from(NOW));
	}

	private void insertEtf(String ticker) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, '테스트ETF', 'LISTED', ?, ?)", ticker, Timestamp.from(NOW), Timestamp.from(NOW));
	}

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}
	}
}
