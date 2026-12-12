package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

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
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 지표 이벤트 기록을 실제 테이블로 확인한다 (MVP-T11, Issue #150).
 */
@DbTest
@Import({RiskProfileEventService.class, RiskProfileEventFlowTest.Config.class})
class RiskProfileEventFlowTest {

	private static final Instant NOW = Instant.parse("2026-12-10T00:00:00Z");
	private static final String ATTEMPT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";

	@Autowired
	private RiskProfileEventService riskProfileEventService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("테스트 시작은 시도 ID·진입 경로·유입 채널을 담아 한 행 남는다")
	void testStart() {
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "share", "copy"));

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
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "home", null));
		riskProfileEventService.record(RiskProfileEvent.testStart(ATTEMPT_ID, "home", null));

		assertThat(rows()).hasSize(1);
	}

	@Test
	@DisplayName("공유 클릭의 공유 방식은 share_channel에 들어가고 시도 ID 없이 여러 번 남는다")
	void shareClickRepeats() {
		riskProfileEventService.record(RiskProfileEvent.shareClick("share"));
		riskProfileEventService.record(RiskProfileEvent.shareClick("copy"));

		assertThat(rows()).extracting(row -> row.get("share_channel")).containsExactly("share", "copy");
		assertThat(rows()).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "share_click")
			.containsEntry("attempt_id", null)
			.containsEntry("ref", null));
	}

	@Test
	@DisplayName("공유 화면 조회는 유입 채널을 담고, 유입 채널이 없어도 시도 ID 없이 여러 번 남는다")
	void shareViewRepeats() {
		riskProfileEventService.record(RiskProfileEvent.shareView("share"));
		riskProfileEventService.record(RiskProfileEvent.shareView(null));

		assertThat(rows()).extracting(row -> row.get("ref")).containsExactly("share", null);
		assertThat(rows()).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "share_view")
			.containsEntry("attempt_id", null));
	}

	@Test
	@DisplayName("기록 시각은 서버 시계다")
	void createdAtIsServerClock() {
		riskProfileEventService.record(RiskProfileEvent.shareView(null));

		assertThat(jdbc.queryForObject("SELECT created_at FROM event_log", LocalDateTime.class))
			.isEqualTo(LocalDateTime.of(2026, 12, 10, 0, 0));
	}

	@Test
	@DisplayName("제출한 시도의 결과 도달은 한 행 남고, 다시 보내도 늘지 않는다")
	void resultReachedOfSubmittedAttempt() {
		insertResponseLog(ATTEMPT_ID);

		riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID));
		riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID));

		assertThat(rows()).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("event_type", "result_reached")
			.containsEntry("attempt_id", ATTEMPT_ID));
	}

	@Test
	@DisplayName("제출하지 않은 시도의 결과 도달은 INVALID_INPUT이고 남지 않는다")
	void resultReachedOfUnsubmittedAttempt() {
		assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.resultReached(ATTEMPT_ID)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		assertThat(rows()).isEmpty();
	}

	@Test
	@DisplayName("있는 종목코드의 ETF 후보 클릭은 시도 ID 없이 여러 번 남는다")
	void candidateClickRepeats() {
		insertEtf("0091P0");

		riskProfileEventService.record(RiskProfileEvent.candidateClick("0091P0"));
		riskProfileEventService.record(RiskProfileEvent.candidateClick("0091P0"));

		assertThat(rows()).hasSize(2).allSatisfy(row -> assertThat(row)
			.containsEntry("event_type", "candidate_click")
			.containsEntry("etf_ticker", "0091P0")
			.containsEntry("attempt_id", null));
	}

	@Test
	@DisplayName("없는 종목코드의 ETF 후보 클릭은 INVALID_INPUT이고 남지 않는다")
	void candidateClickOfUnknownTicker() {
		assertThatThrownBy(() -> riskProfileEventService.record(RiskProfileEvent.candidateClick("000000")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		assertThat(rows()).isEmpty();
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
