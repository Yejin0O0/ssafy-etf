package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 비회원 결과를 계정으로 옮기는 결과 이전을 실제 테이블로 확인한다 (MVP-T12 보충, Issue #191).
 */
@DbTest
@Import({RiskProfileResultService.class, RiskProfileConfig.class, RiskProfileClaimFlowTest.Config.class})
class RiskProfileClaimFlowTest {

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
	@DisplayName("계정 결과가 없는 회원이 버전 없음으로 이전하면 임시 결과가 계정 결과(version 1)가 되고 이전 기록이 남는다")
	void claimIntoEmptyAccount() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		clock.advance(Duration.ofMinutes(3));

		RiskProfileMemberResult result = riskProfileResultService.claimGuestResult(memberId, resultId, null);

		assertThat(result.score().profileType()).isEqualTo("D-M-I");
		assertThat(result.score().investmentPeriod()).isEqualTo("3년+");
		assertThat(result.completedAt()).isEqualTo(LocalDateTime.parse("2026-12-10T00:00:00"));
		assertThat(result.version()).isEqualTo(1L);
		Map<String, Object> claim = jdbc.queryForMap(
			"SELECT claimed_member_id, claimed_at FROM risk_profile_guest_result WHERE result_id = ?", resultId);
		assertThat(claim.get("claimed_member_id")).isEqualTo(memberId);
		assertThat(((LocalDateTime)claim.get("claimed_at"))).isEqualTo(LocalDateTime.parse("2026-12-10T00:03:00"));
		assertThat(jdbc.queryForObject("SELECT answers FROM risk_profile_result WHERE member_id = ?", String.class,
			memberId))
			.isEqualTo(jdbc.queryForObject("SELECT answers FROM risk_profile_guest_result WHERE result_id = ?",
				String.class, resultId));
	}

	@Test
	@DisplayName("확인한 버전이 맞으면 임시 결과의 완료 시각이 계정 결과보다 오래돼도 덮어쓰고 version을 올린다")
	void olderGuestResultOverwritesAccount() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		clock.advance(Duration.ofMinutes(10));
		submitAsMember(memberId, 1, 1);
		long seen = riskProfileResultService.getMemberResult(memberId).version();

		RiskProfileMemberResult result = riskProfileResultService.claimGuestResult(memberId, resultId, seen);

		assertThat(result.score().profileType()).isEqualTo("D-M-I");
		assertThat(result.completedAt()).isEqualTo(LocalDateTime.parse("2026-12-10T00:00:00"));
		assertThat(result.version()).isEqualTo(seen + 1);
	}

	@Test
	@DisplayName("확인한 뒤 계정 결과가 바뀌었으면 RISK_PROFILE_RESULT_VERSION_CHANGED이고 계정 결과와 임시 결과는 그대로다")
	void changedAccountIsNotOverwritten() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		submitAsMember(memberId, 1, 1);
		long seen = riskProfileResultService.getMemberResult(memberId).version();
		submitAsMember(memberId, 1, 2);

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, seen)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_RESULT_VERSION_CHANGED);
		RiskProfileMemberResult account = riskProfileResultService.getMemberResult(memberId);
		assertThat(account.score().profileType()).isEqualTo("S-M-I");
		assertThat(account.score().investmentPeriod()).isEqualTo("1~3년");
		assertThat(account.version()).isEqualTo(seen + 1);
		assertThat(claimedMemberOf(resultId)).isNull();
	}

	@Test
	@DisplayName("결과 없음을 확인했는데 그사이 계정 결과가 생겼으면 RISK_PROFILE_RESULT_VERSION_CHANGED다")
	void accountCreatedAfterSeeingNone() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		submitAsMember(memberId, 1, 1);

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, null)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_RESULT_VERSION_CHANGED);
		assertThat(riskProfileResultService.getMemberResult(memberId).score().profileType()).isEqualTo("S-M-I");
	}

	@Test
	@DisplayName("계정 결과가 있다고 확인했는데 없으면 RISK_PROFILE_RESULT_VERSION_CHANGED다")
	void accountMissingAfterSeeingOne() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, 1L)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_RESULT_VERSION_CHANGED);
		assertThat(riskProfileResultService.findMemberResult(memberId)).isEmpty();
	}

	@Test
	@DisplayName("성공 응답이 유실돼 같은 회원이 같은 resultId로 다시 보내면 계정 결과를 바꾸지 않고 저장된 결과를 돌려준다")
	void sameMemberRetryReturnsStoredResult() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		RiskProfileMemberResult first = riskProfileResultService.claimGuestResult(memberId, resultId, null);
		clock.advance(Duration.ofHours(30));

		RiskProfileMemberResult retried = riskProfileResultService.claimGuestResult(memberId, resultId, null);

		assertThat(retried).isEqualTo(first);
		assertThat(riskProfileResultService.getMemberResult(memberId).version()).isEqualTo(1L);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 회원이 같은 resultId로 동시에 여러 번 보내도 모두 성공하고 같은 계정 결과를 받는다")
	void concurrentSameMemberClaims() throws Exception {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("동시투자자");
		ExecutorService executor = Executors.newFixedThreadPool(4);
		try {
			CountDownLatch ready = new CountDownLatch(4);
			List<Callable<RiskProfileMemberResult>> claims = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				claims.add(() -> {
					ready.countDown();
					ready.await();
					return riskProfileResultService.claimGuestResult(memberId, resultId, null);
				});
			}
			List<RiskProfileMemberResult> results = new ArrayList<>();
			for (Future<RiskProfileMemberResult> result : executor.invokeAll(claims)) {
				results.add(result.get());
			}

			assertThat(results).allSatisfy(result -> assertThat(result).isEqualTo(results.getFirst()));
			assertThat(results.getFirst().version()).isEqualTo(1L);
		} finally {
			executor.shutdownNow();
			// 트랜잭션 밖이라 직접 지운다. 회원을 지우면 계정 결과와 이전 기록이 함께 지워진다
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
			jdbc.update("DELETE FROM risk_profile_guest_result WHERE result_id = ?", resultId);
			jdbc.update("DELETE FROM risk_profile_response_log WHERE result_id = ?", resultId);
		}
	}

	@Test
	@DisplayName("다른 회원이 이미 이전한 resultId는 RISK_PROFILE_GUEST_RESULT_UNAVAILABLE이고 요청한 회원의 계정 결과는 그대로다")
	void claimedByOtherMemberIsRejected() {
		String resultId = submitAsGuest(2, 3);
		long owner = insertMember("투자자1");
		long other = insertMember("투자자2");
		submitAsMember(other, 1, 1);
		riskProfileResultService.claimGuestResult(owner, resultId, null);

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(other, resultId, 1L)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_GUEST_RESULT_UNAVAILABLE);
		assertThat(riskProfileResultService.getMemberResult(other).score().profileType()).isEqualTo("S-M-I");
		assertThat(claimedMemberOf(resultId)).isEqualTo(owner);
	}

	@Test
	@DisplayName("만든 지 24시간이 지난 미이전 결과는 정리 전이어도 RISK_PROFILE_GUEST_RESULT_UNAVAILABLE이다")
	void expiredGuestResultIsRejected() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		clock.advance(Duration.ofHours(24));

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, null)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_GUEST_RESULT_UNAVAILABLE);
		assertThat(riskProfileResultService.findMemberResult(memberId)).isEmpty();
	}

	@Test
	@DisplayName("24시간이 되기 직전의 미이전 결과는 이전할 수 있다")
	void guestResultJustBeforeExpiryIsClaimable() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		clock.advance(Duration.ofHours(24).minusSeconds(1));

		assertThat(riskProfileResultService.claimGuestResult(memberId, resultId, null).version()).isEqualTo(1L);
	}

	@Test
	@DisplayName("없는 resultId(정리됐거나 처음부터 없던 값)는 RISK_PROFILE_GUEST_RESULT_UNAVAILABLE이다")
	void unknownResultIdIsRejected() {
		long memberId = insertMember("투자자1");

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId,
			UUID.randomUUID().toString(), null))).isEqualTo(RiskProfileErrorCode.RISK_PROFILE_GUEST_RESULT_UNAVAILABLE);
	}

	@Test
	@DisplayName("탈퇴한 회원이 남은 토큰으로 이전하면 MEMBER_NOT_FOUND이고 임시 결과는 이전되지 않는다")
	void withdrawnMemberCannotClaim() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		jdbc.update("DELETE FROM member WHERE id = ?", memberId);

		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, null)))
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		assertThat(errorCodeOf(() -> riskProfileResultService.claimGuestResult(memberId, resultId, 1L)))
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		assertThat(claimedMemberOf(resultId)).isNull();
	}

	@Test
	@DisplayName("이전한 행은 이전한 지 24시간이 지나면 하루 한 번 정리에서 지워지고 응답 로그는 남는다")
	void claimedRowIsCleanedUpAfterRetention() {
		String resultId = submitAsGuest(2, 3);
		long memberId = insertMember("투자자1");
		clock.advance(Duration.ofHours(23));
		riskProfileResultService.claimGuestResult(memberId, resultId, null);

		clock.advance(Duration.ofHours(23));
		riskProfileResultService.cleanUpGuestResults();
		assertThat(claimedMemberOf(resultId)).isEqualTo(memberId);

		clock.advance(Duration.ofHours(1));
		riskProfileResultService.cleanUpGuestResults();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result WHERE result_id = ?",
			Integer.class, resultId)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log WHERE result_id = ?",
			Integer.class, resultId)).isEqualTo(1);
		assertThat(riskProfileResultService.getMemberResult(memberId).score().profileType()).isEqualTo("D-M-I");
	}

	private Long claimedMemberOf(String resultId) {
		return jdbc.queryForObject("SELECT claimed_member_id FROM risk_profile_guest_result WHERE result_id = ?",
			Long.class, resultId);
	}

	private String submitAsGuest(int swing, int period) {
		return submit(null, swing, period).resultId();
	}

	private void submitAsMember(long memberId, int swing, int period) {
		submit(memberId, swing, period);
	}

	/** 흔들림 축만 고르고(1=S, 2=D) 나머지는 M·I, 투자 기간은 q10 순번, 관심 분야는 반도체 */
	private RiskProfileSubmitResult submit(Long memberId, int swing, int period) {
		List<RiskProfileAnswer> answers = RiskProfileScoringTest
			.answers(swing, swing, swing, 1, 1, 1, 1, 1, 1, period, 1).entrySet().stream()
			.map(entry -> new RiskProfileAnswer(entry.getKey(), entry.getValue()))
			.toList();
		return riskProfileResultService.submit(memberId, new RiskProfileSubmission(UUID.randomUUID().toString(),
			questions.questionVersion(), answers, "home", null));
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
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
