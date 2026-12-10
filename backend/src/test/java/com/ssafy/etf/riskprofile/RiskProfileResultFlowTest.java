package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.ErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 제출·채점과 저장을 실제 테이블로 확인한다 (MVP-T04 보충, MVP-T10, MVP-T12, Issue #96).
 */
@DbTest
@Import({RiskProfileResultService.class, RiskProfileConfig.class, RiskProfileResultFlowTest.Config.class})
class RiskProfileResultFlowTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");

	@Autowired
	private RiskProfileResultService riskProfileResultService;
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
	@DisplayName("비회원 제출은 resultId를 받고 임시 결과와 응답 로그가 1건씩 저장된다")
	void guestSubmission() {
		String attemptId = UUID.randomUUID().toString();

		RiskProfileSubmitResult result = riskProfileResultService.submit(null, submission(attemptId, 1, 1, "share",
			"copy"));

		assertThat(result.resultId()).isNotNull();
		assertThat(result.score().profileType()).isEqualTo("S-M-I");
		assertThat(result.questionVersion()).isEqualTo(1);
		assertThat(jdbc.queryForMap("SELECT member_id, result_id, profile_type, question_version, entry_path, "
			+ "channel, JSON_UNQUOTE(JSON_EXTRACT(answers, '$.q03')) AS q03 FROM risk_profile_response_log "
			+ "WHERE attempt_id = ?", attemptId))
			.containsEntry("member_id", null)
			.containsEntry("result_id", result.resultId())
			.containsEntry("profile_type", "S-M-I")
			.containsEntry("question_version", 1)
			.containsEntry("entry_path", "share")
			.containsEntry("channel", "copy")
			.containsEntry("q03", "q03-1");
		assertThat(jdbc.queryForMap("SELECT profile_type, investment_period, interest_topic, claimed_member_id "
			+ "FROM risk_profile_guest_result WHERE result_id = ?", result.resultId()))
			.containsEntry("profile_type", "S-M-I")
			.containsEntry("investment_period", "1년 안")
			.containsEntry("interest_topic", "반도체")
			.containsEntry("claimed_member_id", null);
		assertThat(countResults()).isZero();
	}

	@Test
	@DisplayName("회원 제출은 resultId 없이 회원 결과를 덮어쓰고 version을 올리며, 응답 로그에 회원 ID를 남긴다")
	void memberSubmissionOverwrites() {
		long memberId = insertMember("투자자1");

		RiskProfileSubmitResult first = riskProfileResultService.submit(memberId,
			submission(UUID.randomUUID().toString(), 1, 1, "home", null));
		clock.advance(Duration.ofMinutes(5));
		riskProfileResultService.submit(memberId, submission(UUID.randomUUID().toString(), 2, 3, "home", null));

		assertThat(first.resultId()).isNull();
		assertThat(jdbc.queryForMap("SELECT profile_type, investment_period, version, "
			+ "DATE_FORMAT(completed_at, '%Y-%m-%dT%H:%i:%s') AS completed_at FROM risk_profile_result "
			+ "WHERE member_id = ?", memberId))
			.containsEntry("profile_type", "D-M-I")
			.containsEntry("investment_period", "3년+")
			.containsEntry("version", 2L)
			.containsEntry("completed_at", "2026-12-10T00:05:00");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log WHERE member_id = ?",
			Integer.class, memberId)).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result", Integer.class)).isZero();
	}

	@Test
	@DisplayName("같은 시도·같은 답을 다시 보내면 첫 결과가 그대로 오고 로그와 회원 결과가 늘거나 바뀌지 않는다")
	void resendReturnsFirstResult() {
		long memberId = insertMember("투자자1");
		String attemptId = UUID.randomUUID().toString();
		RiskProfileSubmitResult first = riskProfileResultService.submit(memberId,
			submission(attemptId, 1, 1, "home", null));
		clock.advance(Duration.ofHours(23));

		RiskProfileSubmitResult again = riskProfileResultService.submit(memberId,
			submission(attemptId, 1, 1, "home", null));

		assertThat(again).isEqualTo(first);
		assertThat(countLogs(attemptId)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT version FROM risk_profile_result WHERE member_id = ?", Long.class,
			memberId)).isEqualTo(1L);
	}

	@Test
	@DisplayName("비회원의 재전송도 같은 resultId를 돌려주고 임시 결과를 새로 만들지 않는다")
	void guestResendKeepsResultId() {
		String attemptId = UUID.randomUUID().toString();
		RiskProfileSubmitResult first = riskProfileResultService.submit(null, submission(attemptId, 2, 2, "home",
			null));

		RiskProfileSubmitResult again = riskProfileResultService.submit(null, submission(attemptId, 2, 2, "home",
			null));

		assertThat(again).isEqualTo(first);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result", Integer.class))
			.isEqualTo(1);
	}

	@Test
	@DisplayName("그사이 문항 버전과 선택지가 바뀌어도 이미 채점한 시도의 재전송은 응답 로그의 첫 결과를 돌려준다")
	void resendAfterVersionChange() {
		String attemptId = UUID.randomUUID().toString();
		RiskProfileSubmitResult first = riskProfileResultService.submit(null, submission(attemptId, 1, 2, "home",
			null));
		// 첫 제출이 옛 버전(0)의, 지금은 없는 투자 기간 선택지로 채점됐던 것처럼 만든다
		jdbc.update("UPDATE risk_profile_response_log SET question_version = 0, investment_period = '6개월 안', "
			+ "risk_limit = 5 WHERE attempt_id = ?", attemptId);

		RiskProfileSubmitResult again = riskProfileResultService.submit(null,
			new RiskProfileSubmission(attemptId, 0, answers(1, 2), "home", null));

		assertThat(again.score().profileType()).isEqualTo(first.score().profileType());
		assertThat(again.score().investmentPeriod()).isEqualTo("6개월 안");
		assertThat(again.score().riskLimit()).isEqualTo(5);
		assertThat(again.resultId()).isEqualTo(first.resultId());
		assertThat(again.questionVersion()).isZero();
	}

	@Test
	@DisplayName("같은 시도에 다른 답이 오면 RISK_PROFILE_ATTEMPT_CONFLICT다")
	void differentAnswersConflict() {
		String attemptId = UUID.randomUUID().toString();
		riskProfileResultService.submit(null, submission(attemptId, 1, 1, "home", null));

		assertThat(errorCodeOf(() -> riskProfileResultService.submit(null, submission(attemptId, 2, 1, "home",
			null)))).isEqualTo(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_CONFLICT);
		assertThat(countLogs(attemptId)).isEqualTo(1);
	}

	@Test
	@DisplayName("다른 회원이나 비회원이 같은 시도 ID로 보내면 결과를 돌려주지 않고 RISK_PROFILE_ATTEMPT_CONFLICT다")
	void otherSubmitterConflict() {
		long memberId = insertMember("투자자1");
		long otherId = insertMember("투자자2");
		String attemptId = UUID.randomUUID().toString();
		riskProfileResultService.submit(memberId, submission(attemptId, 1, 1, "home", null));

		assertThat(errorCodeOf(() -> riskProfileResultService.submit(otherId, submission(attemptId, 1, 1, "home",
			null)))).isEqualTo(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_CONFLICT);
		assertThat(errorCodeOf(() -> riskProfileResultService.submit(null, submission(attemptId, 1, 1, "home",
			null)))).isEqualTo(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_CONFLICT);
	}

	@Test
	@DisplayName("첫 제출 뒤 24시간이 지난 시도를 다시 보내면 RISK_PROFILE_ATTEMPT_EXPIRED이고 새로 저장하지 않는다")
	void resendAfterRecoveryPeriod() {
		String attemptId = UUID.randomUUID().toString();
		riskProfileResultService.submit(null, submission(attemptId, 1, 1, "home", null));
		clock.advance(Duration.ofHours(24));

		assertThat(errorCodeOf(() -> riskProfileResultService.submit(null, submission(attemptId, 1, 1, "home",
			null)))).isEqualTo(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_EXPIRED);
		assertThat(countLogs(attemptId)).isEqualTo(1);
	}

	@Test
	@DisplayName("문항 버전이 다르거나 답이 잘못된 새 제출은 저장하지 않는다")
	void invalidSubmissionStoresNothing() {
		String attemptId = UUID.randomUUID().toString();

		assertThat(errorCodeOf(() -> riskProfileResultService.submit(null,
			new RiskProfileSubmission(attemptId, 2, answers(1, 1), "home", null))))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_QUESTION_VERSION_CHANGED);
		assertThat(countLogs(attemptId)).isZero();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 시도·같은 답이 동시에 오면 로그와 임시 결과는 하나이고 모든 응답이 같다")
	void concurrentSameAttempt() throws Exception {
		String attemptId = UUID.randomUUID().toString();
		ExecutorService executor = Executors.newFixedThreadPool(4);
		try {
			CountDownLatch ready = new CountDownLatch(4);
			List<Callable<RiskProfileSubmitResult>> submits = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				submits.add(() -> {
					ready.countDown();
					ready.await();
					return riskProfileResultService.submit(null, submission(attemptId, 1, 1, "home", null));
				});
			}
			List<RiskProfileSubmitResult> results = new ArrayList<>();
			for (Future<RiskProfileSubmitResult> result : executor.invokeAll(submits)) {
				results.add(result.get());
			}

			assertThat(results).allSatisfy(result -> assertThat(result).isEqualTo(results.getFirst()));
			assertThat(countLogs(attemptId)).isEqualTo(1);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result WHERE result_id = ?",
				Integer.class, results.getFirst().resultId())).isEqualTo(1);
		} finally {
			executor.shutdownNow();
			// 트랜잭션 밖이라 직접 지운다
			jdbc.update("DELETE FROM risk_profile_guest_result WHERE result_id IN "
				+ "(SELECT result_id FROM risk_profile_response_log WHERE attempt_id = ?)", attemptId);
			jdbc.update("DELETE FROM risk_profile_response_log WHERE attempt_id = ?", attemptId);
		}
	}

	/** 흔들림 축만 고르고(1=S, 2=D) 나머지는 M·I, 투자 기간은 q10 순번, 관심 분야는 반도체 */
	private static RiskProfileSubmission submission(String attemptId, int swing, int period, String entryPath,
		String channel) {
		return new RiskProfileSubmission(attemptId, 1, answers(swing, period), entryPath, channel);
	}

	private static List<RiskProfileAnswer> answers(int swing, int period) {
		return RiskProfileScoringTest.answers(swing, swing, swing, 1, 1, 1, 1, 1, 1, period, 1).entrySet().stream()
			.map(entry -> new RiskProfileAnswer(entry.getKey(), entry.getValue()))
			.toList();
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private int countLogs(String attemptId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log WHERE attempt_id = ?",
			Integer.class, attemptId);
	}

	private int countResults() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_result", Integer.class);
	}

	private static ErrorCode errorCodeOf(Runnable action) {
		return catchThrowableOfType(BusinessException.class, action::run).getErrorCode();
	}

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}
	}
}
