package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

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
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.member.SocialProvider;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 이메일 로그인과 로그인 잠금을 실제 테이블로 확인한다 (MVP-A02, 인증 설계 04).
 */
@DbTest
@Import({LoginService.class, LoginTokenService.class, AccessTokenProvider.class, MyBatisRefreshTokenStore.class,
	LoginFlowTest.Config.class})
class LoginFlowTest {

	private static final Instant START = Instant.parse("2026-12-07T00:00:00Z");
	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "password1!";

	@Autowired
	private LoginService loginService;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private PasswordEncoder passwordEncoder;
	@Autowired
	private MutableClock clock;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("없는 이메일, 틀린 비밀번호, 카카오 계정만 있는 이메일은 모두 같은 AUTH_LOGIN_FAILED다")
	void failsSameForUnknownEmailAndWrongPassword() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		long kakaoMember = insertMember("카카오");
		memberMapper.insertSocialAccount(kakaoMember, SocialProvider.KAKAO, "1234567890", START);

		BusinessException unknownEmail = loginFails("nobody@example.com", PASSWORD);
		BusinessException wrongPassword = loginFails(EMAIL, "wrong-password1!");
		BusinessException kakaoOnly = loginFails("kakao@example.com", PASSWORD);

		for (BusinessException ex : new BusinessException[] {unknownEmail, wrongPassword, kakaoOnly}) {
			assertThat(ex.getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
			assertThat(ex.getMessage()).isEqualTo(unknownEmail.getMessage());
		}
	}

	@Test
	@DisplayName("맞는 이메일과 비밀번호면 토큰을 주고, 대소문자가 다른 이메일도 같은 계정이다")
	void issuesTokensForCorrectPassword() {
		long memberId = insertEmailMember("투자자1", EMAIL, PASSWORD);

		LoginTokens tokens = loginService.login(" User@Example.com ", PASSWORD);

		assertThat(loginTokenService.authenticate(tokens.accessToken()).memberId()).isEqualTo(memberId);
	}

	@Test
	@DisplayName("4번 틀린 뒤 맞는 비밀번호는 성공하고, 실패 횟수가 0부터 다시 센다")
	void succeedsAfterFourFailuresAndResetsFailCount() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		failTimes(EMAIL, 4);

		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();

		failTimes(EMAIL, 4);
		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();
	}

	@Test
	@DisplayName("5번 틀리면 맞는 비밀번호도 AUTH_LOGIN_LOCKED이고, 10분이 지나면 로그인된다")
	void locksAfterFiveFailuresAndUnlocksAfterTenMinutes() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		failTimes(EMAIL, 5);

		assertThat(loginFails(EMAIL, PASSWORD).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
		clock.advance(Duration.ofMinutes(10).minusSeconds(1));
		assertThat(loginFails(EMAIL, PASSWORD).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);

		clock.advance(Duration.ofSeconds(1));
		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();
	}

	@Test
	@DisplayName("잠금이 풀린 뒤 다시 틀리면 1번째 실패로 센다")
	void countsFromOneAfterLockExpires() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		failTimes(EMAIL, 5);
		clock.advance(Duration.ofMinutes(10));

		failTimes(EMAIL, 4);

		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();
	}

	@Test
	@DisplayName("가입하지 않은 이메일도 5번 틀리면 AUTH_LOGIN_LOCKED이고, 대소문자만 다른 이메일은 같은 이메일로 센다")
	void locksUnknownEmailAfterFiveFailures() {
		failTimes("nobody@example.com", 4);
		assertThat(loginFails("Nobody@Example.com", PASSWORD).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);

		assertThat(loginFails("nobody@example.com", PASSWORD).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
	}

	@Test
	@DisplayName("비밀번호 재설정이 잠금을 풀면 잠긴 이메일도 바로 로그인된다")
	void unlockAfterPasswordResetAllowsLogin() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		failTimes(EMAIL, 5);

		loginService.unlock(Email.of("USER@example.com"));

		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();
	}

	@Test
	@DisplayName("정리 작업은 마지막 실패에서 하루가 지난 기록만 지운다")
	void cleansUpFailuresOlderThanOneDay() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);
		failTimes(EMAIL, 4);
		clock.advance(Duration.ofDays(1));
		failTimes("recent@example.com", 5);

		loginService.cleanUp();

		failTimes(EMAIL, 4);
		assertThat(loginService.login(EMAIL, PASSWORD)).isNotNull();
		assertThat(loginFails("recent@example.com", PASSWORD).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("실패 횟수는 AUTH_LOGIN_FAILED를 던진 뒤에도 커밋돼 남는다")
	void keepsFailCountAfterLoginFailedError() {
		String email = "commit-check@example.com";
		try {
			failTimes(email, 5);

			assertThat(loginFails(email, PASSWORD).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
		} finally {
			// 트랜잭션 밖이라 직접 지운다
			new JdbcTemplate(dataSource).update("DELETE FROM login_failure WHERE email = ?", email);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("동시에 10번 틀려도 5번만 비밀번호를 비교하고 나머지는 AUTH_LOGIN_LOCKED다")
	void locksAfterFiveFailuresEvenWhenConcurrent() throws Exception {
		String email = "concurrent@example.com";
		ExecutorService executor = Executors.newFixedThreadPool(10);
		try {
			List<Callable<BusinessException>> attempts = new ArrayList<>();
			for (int i = 0; i < 10; i++) {
				attempts.add(() -> loginFails(email, "wrong-password1!"));
			}
			List<Object> codes = new ArrayList<>();
			for (Future<BusinessException> result : executor.invokeAll(attempts)) {
				codes.add(result.get().getErrorCode());
			}

			assertThat(codes).filteredOn(AuthErrorCode.AUTH_LOGIN_FAILED::equals).hasSize(5);
			assertThat(codes).filteredOn(AuthErrorCode.AUTH_LOGIN_LOCKED::equals).hasSize(5);
		} finally {
			executor.shutdownNow();
			new JdbcTemplate(dataSource).update("DELETE FROM login_failure WHERE email = ?", email);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("다른 요청이 실패 기록 행을 잡은 동안 잠금이 풀리면, 기다리던 로그인은 맞는 비밀번호로 성공한다")
	void judgesLockWithTimeAfterWaitingForRow() throws Exception {
		String email = "wait-unlock@example.com";
		long memberId = insertEmailMember("대기풀림", email, PASSWORD);
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			jdbc.update("INSERT INTO login_failure VALUES (?, 5, ?, ?)", email,
				Timestamp.from(clock.instant().plus(Duration.ofMinutes(1))), Timestamp.from(clock.instant()));

			Object result = whileRowIsHeld(email, () -> loginService.login(email, PASSWORD),
				() -> clock.advance(Duration.ofMinutes(2)));

			assertThat(result).isInstanceOf(LoginTokens.class);
		} finally {
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("기다리던 요청이 5번째 실패가 되면, 잠금은 행을 잡은 시각부터 10분이다")
	void locksFromTimeAfterWaitingForRow() throws Exception {
		String email = "wait-lock@example.com";
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		try {
			jdbc.update("INSERT INTO login_failure VALUES (?, 4, NULL, ?)", email, Timestamp.from(clock.instant()));

			Object result = whileRowIsHeld(email, () -> loginFails(email, "wrong-password1!").getErrorCode(),
				() -> clock.advance(Duration.ofMinutes(2)));

			assertThat(result).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
			Instant lockedUntil = jdbc.queryForObject("SELECT locked_until FROM login_failure WHERE email = ?",
				Timestamp.class, email).toInstant();
			assertThat(lockedUntil).isEqualTo(clock.instant().plus(Duration.ofMinutes(10)));
		} finally {
			jdbc.update("DELETE FROM login_failure WHERE email = ?", email);
		}
	}

	/**
	 * 다른 연결이 그 이메일의 실패 기록 행을 잡은 동안 {@code attempt}를 시작하고, 시도가 행 잠금 전에 시각을 처음 읽은 뒤
	 * {@code whileWaiting}을 하고 행을 놓는다. 시도는 행을 놓기 전에는 잠금을 얻지 못하므로, 잠금 뒤에 읽는 시각은 언제나
	 * {@code whileWaiting} 뒤의 시각이다. 그래서 시도가 실제로 잠금 대기에 들어갔는지와 관계없이 잠금 전후에 읽은 시각을 가려낸다.
	 */
	private Object whileRowIsHeld(String email, Callable<Object> attempt, Runnable whileWaiting) throws Exception {
		CompletableFuture<Object> result;
		try (Connection holder = dataSource.getConnection()) {
			holder.setAutoCommit(false);
			try (PreparedStatement lock = holder.prepareStatement(
				"SELECT fail_count FROM login_failure WHERE email = ? FOR UPDATE")) {
				lock.setString(1, email);
				lock.executeQuery().close();
			}
			int readsBefore = clock.reads();
			result = CompletableFuture.supplyAsync(() -> {
				try {
					return attempt.call();
				} catch (Exception ex) {
					throw new IllegalStateException(ex);
				}
			});
			// 시도가 행 잠금 전에 시각을 읽을 때까지 기다린다(실패 기록 행을 만들 때 읽는다)
			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (clock.reads() == readsBefore) {
				assertThat(System.nanoTime()).as("시도가 시각을 읽지 않았다").isLessThan(deadline);
				Thread.onSpinWait();
			}
			whileWaiting.run();
			holder.commit();
		}
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	@DisplayName("72바이트를 넘는 비밀번호는 오류 없이 AUTH_LOGIN_FAILED로 센다")
	void countsTooLongPasswordAsFailure() {
		insertEmailMember("투자자1", EMAIL, PASSWORD);

		for (int i = 0; i < 4; i++) {
			assertThat(loginFails(EMAIL, "비밀번호".repeat(10)).getErrorCode())
				.isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		}
		failTimes(EMAIL, 1);

		assertThat(loginFails(EMAIL, PASSWORD).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
	}

	@Test
	@DisplayName("UTF-8 72바이트 비밀번호 뒤에 글자를 더한 비밀번호는 AUTH_LOGIN_FAILED로 세고, 원래 비밀번호로는 로그인된다")
	void rejectsPasswordDifferingOnlyAfter72Bytes() {
		String password = "a1" + "가".repeat(17) + "😀" + "bcd" + "c".repeat(12);
		assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);
		insertEmailMember("투자자1", EMAIL, password);

		for (String longer : new String[] {password + "x", password + "가", password + "😀"}) {
			assertThat(loginFails(EMAIL, longer).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		}
		assertThat(new JdbcTemplate(dataSource).queryForObject(
			"SELECT fail_count FROM login_failure WHERE email = ?", Integer.class, EMAIL)).isEqualTo(3);

		assertThat(loginService.login(EMAIL, password).accessToken()).isNotBlank();
	}

	private void failTimes(String email, int times) {
		for (int i = 0; i < times; i++) {
			assertThat(loginFails(email, "wrong-password1!").getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		}
	}

	private BusinessException loginFails(String email, String password) {
		return catchThrowableOfType(BusinessException.class, () -> loginService.login(email, password));
	}

	private long insertEmailMember(String nickname, String email, String password) {
		long memberId = insertMember(nickname);
		memberMapper.insertLocalAccount(memberId, email, passwordEncoder.encode(password), START);
		return memberId;
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "v1", START);
		memberMapper.insertMember(row);
		return row.getId();
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties(JwtProperties.class)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}

		/** 테스트를 빠르게 하려고 BCrypt 비용만 낮춘다 */
		@Bean
		PasswordEncoder passwordEncoder() {
			return PasswordEncoderConfig.bcrypt(4);
		}
	}
}
