package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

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
 * 비회원 임시 결과의 하루 1회 정리를 실제 테이블로 확인한다 (MVP-T12, ERD 3-1, Issue #126).
 */
@DbTest
@Import({RiskProfileResultService.class, RiskProfileConfig.class, RiskProfileGuestResultCleanupFlowTest.Config.class})
class RiskProfileGuestResultCleanupFlowTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");

	@Autowired
	private RiskProfileResultService riskProfileResultService;
	@Autowired
	private RiskProfileQuestions questions;
	@Autowired
	private MutableClock clock;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		clock.advance(Duration.between(clock.instant(), START));
	}

	@Test
	@DisplayName("만든 지 24시간이 지난 미이전 임시 결과는 정리 뒤 없다(딱 24시간이어도 지운다)")
	void deletesUnclaimedGuestResultAfter24Hours() {
		String older = submitGuest();
		clock.advance(Duration.ofHours(1));
		String exactly24Hours = submitGuest();
		clock.advance(Duration.ofHours(24));

		riskProfileResultService.cleanUpGuestResults();

		assertThat(guestResultExists(older)).isFalse();
		assertThat(guestResultExists(exactly24Hours)).isFalse();
	}

	@Test
	@DisplayName("만든 지 24시간이 안 된 미이전 임시 결과는 남는다")
	void keepsUnclaimedGuestResultWithin24Hours() {
		String fresh = submitGuest();
		clock.advance(Duration.ofHours(24).minusSeconds(1));

		riskProfileResultService.cleanUpGuestResults();

		assertThat(guestResultExists(fresh)).isTrue();
	}

	@Test
	@DisplayName("이전한 지 24시간이 지난 임시 결과는 지워진다")
	void deletesClaimedGuestResult24HoursAfterClaim() {
		String resultId = submitGuest();
		clock.advance(Duration.ofHours(1));
		claim(resultId, insertMember("투자자1"));
		clock.advance(Duration.ofHours(24));

		riskProfileResultService.cleanUpGuestResults();

		assertThat(guestResultExists(resultId)).isFalse();
	}

	@Test
	@DisplayName("만든 지 24시간이 지났어도 이전한 지 24시간이 안 됐으면 남는다")
	void keepsClaimedGuestResultWithin24HoursOfClaim() {
		String resultId = submitGuest();
		clock.advance(Duration.ofHours(23));
		claim(resultId, insertMember("투자자1"));
		clock.advance(Duration.ofHours(23));

		riskProfileResultService.cleanUpGuestResults();

		assertThat(guestResultExists(resultId)).isTrue();
	}

	@Test
	@DisplayName("정리 뒤에도 응답 로그는 그대로다")
	void keepsResponseLogAfterCleanUp() {
		String resultId = submitGuest();
		int logsBefore = countLogs();
		clock.advance(Duration.ofHours(25));

		riskProfileResultService.cleanUpGuestResults();

		assertThat(guestResultExists(resultId)).isFalse();
		assertThat(countLogs()).isEqualTo(logsBefore);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log WHERE result_id = ?",
			Integer.class, resultId)).isEqualTo(1);
	}

	@Test
	@DisplayName("만료된 임시 결과가 한 번에 지우는 양보다 많아도 모두 지우고, 만료 안 된 결과는 남는다")
	void deletesExpiredGuestResultsInBatches() {
		List<String> unclaimed = List.of(submitGuest(), submitGuest(), submitGuest());
		List<String> claimed = List.of(submitGuest(), submitGuest(), submitGuest());
		long memberId = insertMember("투자자1");
		claimed.forEach(resultId -> claim(resultId, memberId));
		clock.advance(Duration.ofHours(25));
		String fresh = submitGuest();

		riskProfileResultService.cleanUpGuestResults(2);

		assertThat(unclaimed).noneMatch(this::guestResultExists);
		assertThat(claimed).noneMatch(this::guestResultExists);
		assertThat(guestResultExists(fresh)).isTrue();
	}

	private String submitGuest() {
		List<RiskProfileAnswer> answers = RiskProfileScoringTest
			.answers(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1).entrySet().stream()
			.map(entry -> new RiskProfileAnswer(entry.getKey(), entry.getValue()))
			.toList();
		return riskProfileResultService.submit(null, new RiskProfileSubmission(UUID.randomUUID().toString(),
			questions.questionVersion(), answers, "home", null)).resultId();
	}

	/** 결과 이전 API가 아직 없어 이전 기록을 직접 적는다 */
	private void claim(String resultId, long memberId) {
		jdbc.update("UPDATE risk_profile_guest_result SET claimed_member_id = ?, claimed_at = ? WHERE result_id = ?",
			memberId, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC), resultId);
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private boolean guestResultExists(String resultId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result WHERE result_id = ?",
			Integer.class, resultId) == 1;
	}

	private int countLogs() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log", Integer.class);
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}
	}
}
