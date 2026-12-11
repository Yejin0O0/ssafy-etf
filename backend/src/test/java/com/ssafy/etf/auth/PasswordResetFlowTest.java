package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.ErrorCode;
import com.ssafy.etf.member.MemberDeletion;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberWithdrawalService;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.member.SocialProvider;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 비밀번호 찾기의 재설정 메일과 재설정을 실제 테이블로 확인한다 (MVP-A04, Issue #115).
 */
@DbTest
@Import({PasswordResetService.class, LoginService.class, MemberWithdrawalService.class, MemberDeletion.class,
	KakaoUnlinkClient.class,
	LoginTokenService.class,
	AccessTokenProvider.class,
	MyBatisRefreshTokenStore.class, PasswordResetFlowTest.Config.class})
class PasswordResetFlowTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");
	private static final String EMAIL = "user@example.com";
	private static final String OLD_PASSWORD = "password1!";
	private static final String NEW_PASSWORD = "newpassword2";

	@Autowired
	private PasswordResetService service;
	@Autowired
	private LoginService loginService;
	@Autowired
	private MemberWithdrawalService withdrawal;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private FakeAuthMailSender mailSender;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private PasswordEncoder passwordEncoder;
	@Autowired
	private MutableClock clock;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private SwitchableTaskExecutor mailExecutor;

	@BeforeEach
	void setUp() {
		mailSender.resetLinks().clear();
		mailSender.failNext(false);
		mailSender.releaseResetLinks();
		mailExecutor.runSynchronously();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("가입한 이메일도 재설정 메일 발송 완료를 기다리지 않고 요청이 끝나며, 링크 기록은 먼저 커밋된다")
	void requestDoesNotWaitForSlowMail() throws Exception {
		String email = "slow-mail@example.com";
		long memberId = insertEmailMember("느린메일", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			mailSender.holdResetLinks();
			mailExecutor.runAsync();

			assertTimeoutPreemptively(Duration.ofSeconds(2), () -> service.request(email));
			assertThat(mailSender.resetLinks()).isEmpty();
			assertThat(countLinks(jdbc, memberId)).isEqualTo(1);

			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			assertThat(mailSender.resetLinks()).singleElement()
				.satisfies(sent -> assertThat(sent.to()).isEqualTo(email));
		} finally {
			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("첫 발송이 지연되면 다음 요청은 대기하고 마지막으로 발송된 링크를 사용할 수 있다")
	void deliversReplacementAfterSlowFirstMail() throws Exception {
		String email = "ordered-reset@example.com";
		long memberId = insertEmailMember("발송순서", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			mailSender.holdResetLinks();
			mailExecutor.runAsync();
			service.request(email);
			assertThat(mailSender.awaitResetLinkStarted()).isTrue();
			String firstHash = jdbc.queryForObject(
				"SELECT token_hash FROM password_reset_token WHERE member_id = ?", String.class, memberId);

			clock.advance(Duration.ofMinutes(1));
			service.request(email);
			assertThat(mailExecutor.queuedTasks()).isEqualTo(1);

			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			assertThat(mailSender.resetLinks()).hasSize(2);
			String firstToken = mailSender.resetLinks().getFirst().token();
			assertThat(SecretHash.of(firstToken)).isEqualTo(firstHash);
			assertThat(resetFails(firstToken, NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
			service.reset(mailSender.lastResetToken(), NEW_PASSWORD);
		} finally {
			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("이전 링크로 재설정하면 발송 중인 새 링크도 무효가 된다")
	void resetInvalidatesLinkAlreadyBeingIssued() throws Exception {
		String email = "reset-during-mail@example.com";
		long memberId = insertEmailMember("발송중재설정", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			service.request(email);
			String firstToken = mailSender.lastResetToken();
			clock.advance(Duration.ofMinutes(1));
			mailSender.holdResetLinks();
			mailExecutor.runAsync();
			service.request(email);
			assertThat(mailSender.awaitResetLinkStarted()).isTrue();

			service.reset(firstToken, NEW_PASSWORD);
			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();

			assertThat(jdbc.queryForObject(
				"SELECT COUNT(*) FROM password_reset_token WHERE member_id = ? AND used_at IS NULL",
				Integer.class, memberId)).isZero();
			assertThat(mailSender.resetLinks()).hasSize(2);
			assertThat(resetFails(mailSender.lastResetToken(), NEW_PASSWORD))
				.isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
		} finally {
			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("새 링크 메일을 보내는 동안 이전 링크는 그대로 쓸 수 있고, 발송에 성공한 뒤에만 AUTH_PASSWORD_RESET_EXPIRED다")
	void previousLinkStaysUntilNewMailSucceeds() throws Exception {
		String email = "replace-later@example.com";
		long memberId = insertEmailMember("교체대기", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			service.request(email);
			String oldToken = mailSender.lastResetToken();
			clock.advance(Duration.ofMinutes(1));
			mailSender.holdResetLinks();
			mailExecutor.runAsync();

			service.request(email);
			assertThat(jdbc.queryForObject(
				"SELECT COUNT(*) FROM password_reset_token WHERE token_hash = ? AND used_at IS NULL", Integer.class,
				SecretHash.of(oldToken))).isEqualTo(1);

			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			assertThat(mailSender.resetLinks()).hasSize(2);
			assertThat(resetFails(oldToken, NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
			service.reset(mailSender.lastResetToken(), NEW_PASSWORD);
		} finally {
			mailSender.releaseResetLinks();
			mailExecutor.awaitSubmitted();
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@DisplayName("발송 대기열이 가득 차 넘기지 못해도 예외 없이 끝나고, 기록이 남지 않아 바로 다시 요청할 수 있다")
	void leavesNoRecordWhenMailQueueRejects() {
		long memberId = insertEmailMember("대기열거절", EMAIL);
		mailExecutor.rejectNext();

		assertThatCode(() -> service.request(EMAIL)).doesNotThrowAnyException();
		assertThat(countLinks(new JdbcTemplate(dataSource), memberId)).isZero();

		service.request(EMAIL);
		assertThat(mailSender.resetLinks()).hasSize(1);
	}

	@Test
	@DisplayName("가입하지 않은 이메일, 카카오 회원, 1분 안의 재요청, 메일 발송 실패, 대기열 거절 모두 예외 없이 똑같이 끝난다")
	void endsTheSameWayForEveryCase() {
		insertEmailMember("투자자1", EMAIL);
		long kakaoMember = insertMember("카카오");
		memberMapper.insertSocialAccount(kakaoMember, SocialProvider.KAKAO, "1234567890", START);
		service.request(EMAIL);

		assertThatCode(() -> service.request("nobody@example.com")).doesNotThrowAnyException();
		assertThatCode(() -> service.request("kakao@example.com")).doesNotThrowAnyException();
		assertThatCode(() -> service.request(EMAIL)).doesNotThrowAnyException();
		clock.advance(Duration.ofMinutes(1));
		mailSender.failNext(true);
		assertThatCode(() -> service.request(EMAIL)).doesNotThrowAnyException();
		mailSender.failNext(false);
		mailExecutor.rejectNext();
		assertThatCode(() -> service.request(EMAIL)).doesNotThrowAnyException();
		assertThat(mailSender.resetLinks()).hasSize(1);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 링크를 별도 트랜잭션에서 동시에 재설정하면 하나만 성공한다")
	void onlyOneConcurrentResetSucceeds() throws Exception {
		long memberId = insertEmailMember("동시재설정", "concurrent-reset@example.com");
		var executor = Executors.newFixedThreadPool(2);
		List<Future<ErrorCode>> attempts = List.of();
		try {
			service.request("concurrent-reset@example.com");
			String token = mailSender.lastResetToken();
			var ready = new CountDownLatch(2);
			var start = new CountDownLatch(1);
			var passwords = Arrays.asList("first-password1", "second-password2");
			attempts = passwords.stream().map(password -> executor.submit(() -> {
				ready.countDown();
				if (!start.await(5, TimeUnit.SECONDS)) {
					throw new IllegalStateException("동시 재설정 시작을 기다리지 못했습니다.");
				}
				try {
					service.reset(token, password);
					return (ErrorCode)null;
				} catch (BusinessException ex) {
					return ex.getErrorCode();
				}
			})).toList();
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			var first = attempts.get(0).get(10, TimeUnit.SECONDS);
			var second = attempts.get(1).get(10, TimeUnit.SECONDS);
			assertThat(Arrays.asList(first, second))
				.containsExactlyInAnyOrder(null, AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
			String winner = first == null ? passwords.get(0) : passwords.get(1);
			String loser = first == null ? passwords.get(1) : passwords.get(0);
			assertThat(loginService.login("concurrent-reset@example.com", winner).accessToken()).isNotBlank();
			assertThat(loginFails("concurrent-reset@example.com", loser)).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		} finally {
			// 시간 초과로 끝나도 작업을 끊고 제한된 시간만 기다린다. 작업이 아직 DB를 바꿀 수 있으면 정리하지 않는다.
			attempts.forEach(attempt -> attempt.cancel(true));
			executor.shutdownNow();
			if (executor.awaitTermination(10, TimeUnit.SECONDS)) {
				JdbcTemplate jdbc = new JdbcTemplate(dataSource);
				jdbc.update("DELETE FROM login_failure WHERE email = ?", "concurrent-reset@example.com");
				jdbc.update("DELETE FROM member WHERE id = ?", memberId);
			}
		}
	}

	@Test
	@DisplayName("UTF-8 72바이트 비밀번호로 재설정한 뒤 같은 비밀번호로 로그인할 수 있다")
	void resetsAndLogsInAtBcryptBoundary() {
		insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		String password = "a1b" + "가".repeat(23);
		service.reset(mailSender.lastResetToken(), password);
		assertThat(loginService.login(EMAIL, password).accessToken()).isNotBlank();
	}

	@Test
	@DisplayName("이모지를 섞은 UTF-8 72바이트 비밀번호로 재설정하면 뒤에 글자를 더한 비밀번호로는 로그인·탈퇴할 수 없고, 그 비밀번호로 탈퇴한다")
	void resetsThenWithdrawsAtBcryptBoundary() {
		long memberId = insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		String password = "a1bc" + "😀".repeat(17);
		assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);
		service.reset(mailSender.lastResetToken(), password);

		assertThat(loginFails(EMAIL, password + "x")).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		assertThat(catchThrowableOfType(BusinessException.class,
			() -> withdrawal.withdraw(memberId, password + "😀")).getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		withdrawal.withdraw(memberId, password);

		assertThat(new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM member WHERE id = ?",
			Integer.class, memberId)).isZero();
	}

	@Test
	@DisplayName("이메일 계정에만 정규화한 주소로 재설정 링크를 보내고, 가입하지 않은 이메일과 카카오 회원도 똑같이 끝난다")
	void sendsLinkOnlyToEmailAccount() {
		insertEmailMember("투자자1", EMAIL);
		long kakaoMember = insertMember("카카오");
		memberMapper.insertSocialAccount(kakaoMember, SocialProvider.KAKAO, "1234567890", START);

		service.request(" User@Example.com ");
		service.request("nobody@example.com");
		service.request("kakao@example.com");

		assertThat(mailSender.resetLinks()).singleElement().satisfies(sent -> {
			assertThat(sent.to()).isEqualTo(EMAIL);
			assertThat(sent.link()).startsWith("http://localhost:5173/password/reset?token=");
			assertThat(sent.token()).isNotBlank();
		});
	}

	@Test
	@DisplayName("같은 이메일로 1분 안에 다시 요청하면 메일을 보내지 않고, 1분이 지나면 다시 보낸다")
	void sendsNothingWithinOneMinute() {
		insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		clock.advance(Duration.ofSeconds(59));

		service.request(EMAIL);
		assertThat(mailSender.resetLinks()).hasSize(1);

		clock.advance(Duration.ofSeconds(1));
		service.request(EMAIL);
		assertThat(mailSender.resetLinks()).hasSize(2);
	}

	@Test
	@DisplayName("30분 안의 링크는 쓸 수 있고, 30분이 지나면 AUTH_PASSWORD_RESET_EXPIRED다")
	void expiresLinkAfterThirtyMinutes() {
		insertEmailMember("투자자1", EMAIL);
		insertEmailMember("투자자2", "late@example.com");
		service.request(EMAIL);
		String token = mailSender.lastResetToken();
		service.request("late@example.com");
		String lateToken = mailSender.lastResetToken();
		clock.advance(Duration.ofMinutes(30).minusSeconds(1));

		service.reset(token, NEW_PASSWORD);

		clock.advance(Duration.ofSeconds(1));
		assertThat(resetFails(lateToken, NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
	}

	@Test
	@DisplayName("이미 쓴 링크와 모르는 링크는 AUTH_PASSWORD_RESET_EXPIRED다")
	void rejectsUsedAndUnknownLink() {
		insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		String token = mailSender.lastResetToken();
		service.reset(token, NEW_PASSWORD);

		assertThat(resetFails(token, "another-password3")).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
		assertThat(resetFails("unknown-token", NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
		assertThat(resetFails("", NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
	}

	@Test
	@DisplayName("새로 요청하면 이전 링크는 AUTH_PASSWORD_RESET_EXPIRED이고 새 링크는 쓸 수 있다")
	void newRequestInvalidatesPreviousLink() {
		insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		String oldToken = mailSender.lastResetToken();
		clock.advance(Duration.ofMinutes(1));
		service.request(EMAIL);
		String newToken = mailSender.lastResetToken();

		assertThat(resetFails(oldToken, NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
		service.reset(newToken, NEW_PASSWORD);
	}

	@Test
	@DisplayName("재설정하면 그 계정의 모든 로그인 묶음이 끝나, 다른 브라우저의 Refresh는 AUTH_REFRESH_INVALID이고 Access도 거부된다")
	void resetRevokesAllLoginFamilies() {
		insertEmailMember("투자자1", EMAIL);
		LoginTokens browserA = loginService.login(EMAIL, OLD_PASSWORD);
		LoginTokens browserB = loginService.login(EMAIL, OLD_PASSWORD);
		service.request(EMAIL);

		service.reset(mailSender.lastResetToken(), NEW_PASSWORD);

		for (LoginTokens tokens : new LoginTokens[] {browserA, browserB}) {
			assertThat(catchThrowableOfType(BusinessException.class,
				() -> loginTokenService.refresh(tokens.refreshToken())).getErrorCode())
				.isEqualTo(AuthErrorCode.AUTH_REFRESH_INVALID);
			assertThat(catchThrowableOfType(BusinessException.class,
				() -> loginTokenService.authenticate(tokens.accessToken())).getErrorCode())
				.isEqualTo(AuthErrorCode.AUTH_TOKEN_INVALID);
		}
	}

	@Test
	@DisplayName("5번 틀려 잠긴 이메일도 재설정 뒤 새 비밀번호로 바로 로그인되고, 이전 비밀번호는 맞지 않는다")
	void resetUnlocksLockedEmail() {
		insertEmailMember("투자자1", EMAIL);
		for (int i = 0; i < LoginService.MAX_FAILURES; i++) {
			catchThrowable(() -> loginService.login(EMAIL, "wrong-password9"));
		}
		assertThat(loginFails(EMAIL, NEW_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
		service.request(EMAIL);

		service.reset(mailSender.lastResetToken(), NEW_PASSWORD);

		assertThat(loginService.login(EMAIL, NEW_PASSWORD).accessToken()).isNotBlank();
		assertThat(loginFails(EMAIL, OLD_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
	}

	@Test
	@DisplayName("새 비밀번호가 규칙에 맞지 않으면 INVALID_INPUT이고, 비밀번호는 그대로이며 링크는 다시 쓸 수 있다")
	void rejectsPasswordAgainstRule() {
		String email = "user1@example.com";
		insertEmailMember("투자자1", email);
		service.request(email);
		String token = mailSender.lastResetToken();

		// 7자, 숫자 없음, 영문 없음, 65자, 이메일과 같음(대소문자 무시), 없음
		for (String invalid : new String[] {"short1a", "onlyletters", "12345678", "a1".repeat(32) + "b",
			"User1@Example.com", "a1" + "가".repeat(24), null}) {
			assertThat(resetFails(token, invalid)).isEqualTo(CommonErrorCode.INVALID_INPUT);
		}

		assertThat(loginService.login(email, OLD_PASSWORD).accessToken()).isNotBlank();
		service.reset(token, NEW_PASSWORD);
		assertThat(loginService.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("메일을 보내지 못해도 예외 없이 끝나고, 기록이 남지 않아 바로 다시 요청할 수 있다")
	void leavesNoRecordWhenMailFails() throws Exception {
		String email = "mail-fail@example.com";
		long memberId = insertEmailMember("메일실패", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			mailSender.failNext(true);
			mailExecutor.runAsync();
			assertThatCode(() -> service.request(email)).doesNotThrowAnyException();
			mailExecutor.awaitSubmitted();
			assertThat(countLinks(jdbc, memberId)).isZero();

			mailSender.failNext(false);
			service.request(email);
			mailExecutor.awaitSubmitted();
			assertThat(mailSender.resetLinks()).hasSize(1);
		} finally {
			mailExecutor.awaitSubmitted();
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("교체 메일 발송에 실패하면 이전 미사용 링크와 원래 만료 시각을 유지하고 즉시 재요청할 수 있다")
	void failedReplacementKeepsPreviousLinkUntilOriginalExpiry() {
		String email = "replacement-fail@example.com";
		long memberId = insertEmailMember("교체메일실패", email);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			service.request(email);
			String oldToken = mailSender.lastResetToken();
			LocalDateTime originalExpiry = jdbc.queryForObject(
				"SELECT expires_at FROM password_reset_token WHERE member_id = ?", LocalDateTime.class, memberId);
			clock.advance(Duration.ofMinutes(1));
			mailSender.failNext(true);
			service.request(email);
			assertThat(jdbc.queryForObject(
				"SELECT expires_at FROM password_reset_token WHERE member_id = ?", LocalDateTime.class, memberId))
				.isEqualTo(originalExpiry);
			service.reset(oldToken, NEW_PASSWORD);
			assertThat(loginService.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
			mailSender.failNext(false);
			service.request(email);
			assertThat(mailSender.resetLinks()).hasSize(2);
			assertThat(resetFails(oldToken, OLD_PASSWORD)).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED);
			service.reset(mailSender.lastResetToken(), OLD_PASSWORD);
		} finally {
			mailSender.failNext(false);
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@DisplayName("정리는 만료된 지 하루가 지난 재설정 링크만 지운다")
	void cleansUpExpiredLinks() {
		long oldMember = insertEmailMember("투자자1", EMAIL);
		service.request(EMAIL);
		clock.advance(Duration.ofMinutes(30).plusDays(1));
		long freshMember = insertEmailMember("투자자2", "fresh@example.com");
		service.request("fresh@example.com");

		service.cleanUp();

		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		String countByMember = "SELECT COUNT(*) FROM password_reset_token WHERE member_id = ?";
		assertThat(jdbc.queryForObject(countByMember, Integer.class, oldMember)).isZero();
		assertThat(jdbc.queryForObject(countByMember, Integer.class, freshMember)).isEqualTo(1);
	}

	private static int countLinks(JdbcTemplate jdbc, long memberId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_token WHERE member_id = ?", Integer.class,
			memberId);
	}

	private ErrorCode resetFails(String token, String password) {
		return catchThrowableOfType(BusinessException.class, () -> service.reset(token, password)).getErrorCode();
	}

	private ErrorCode loginFails(String email, String password) {
		return catchThrowableOfType(BusinessException.class, () -> loginService.login(email, password))
			.getErrorCode();
	}

	private long insertEmailMember(String nickname, String email) {
		long memberId = insertMember(nickname);
		memberMapper.insertLocalAccount(memberId, email, passwordEncoder.encode(OLD_PASSWORD), START);
		return memberId;
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "v1", START);
		memberMapper.insertMember(row);
		return row.getId();
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties({JwtProperties.class, PasswordResetProperties.class, KakaoProperties.class})
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}

		@Bean
		FakeAuthMailSender mailSender() {
			return new FakeAuthMailSender();
		}

		@Bean(AuthMailConfig.EXECUTOR)
		SwitchableTaskExecutor authMailExecutor() {
			return new SwitchableTaskExecutor();
		}

		/** 테스트를 빠르게 하려고 BCrypt 비용만 낮춘다 */
		@Bean
		PasswordEncoder passwordEncoder() {
			return PasswordEncoderConfig.bcrypt(4);
		}
	}
}
