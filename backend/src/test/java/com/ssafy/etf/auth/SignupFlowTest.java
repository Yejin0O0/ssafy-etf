package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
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
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.member.NewEmailMember;
import com.ssafy.etf.member.Terms;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 이메일 회원가입을 실제 테이블로 확인한다 (MVP-A01, Issue #23).
 */
@DbTest
@Import({SignupService.class, EmailVerificationService.class, MemberService.class, LoginService.class,
	LoginTokenService.class, AccessTokenProvider.class, MyBatisRefreshTokenStore.class, SignupFlowTest.Config.class})
class SignupFlowTest {

	private static final Instant START = Instant.parse("2026-12-08T00:00:00Z");
	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "password1!";

	@Autowired
	private SignupService signupService;
	@Autowired
	private EmailVerificationService emailVerificationService;
	@Autowired
	private MemberService memberService;
	@Autowired
	private LoginService loginService;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private FakeAuthMailSender mailSender;
	@Autowired
	private MutableClock clock;
	@Autowired
	private DataSource dataSource;

	@BeforeEach
	void setUp() {
		mailSender.sent().clear();
		mailSender.failNext(false);
	}

	@Test
	@DisplayName("가입하면 증표의 이메일로 계정을 만들고 바로 로그인 상태이며, 약관 버전과 동의 시각을 저장한다")
	void signsUpAndLogsIn() {
		String proof = verify(" User@Example.com ");
		clock.advance(Duration.ofMinutes(5));
		Instant signedUpAt = clock.instant();

		LoginTokens tokens = signupService.signup(new EmailSignup(proof, PASSWORD, "투자자1"));

		long memberId = loginTokenService.authenticate(tokens.accessToken()).memberId();
		Map<String, Object> member = new JdbcTemplate(dataSource).queryForMap(
			"SELECT m.nickname, m.terms_version, la.email FROM member m "
				+ "JOIN local_account la ON la.member_id = m.id WHERE m.id = ?",
			memberId);
		assertThat(member).containsEntry("nickname", "투자자1")
			.containsEntry("terms_version", Terms.CURRENT_VERSION)
			.containsEntry("email", EMAIL);
		Timestamp agreedAt = new JdbcTemplate(dataSource).queryForObject(
			"SELECT terms_agreed_at FROM member WHERE id = ?", Timestamp.class, memberId);
		assertThat(agreedAt.toInstant()).isEqualTo(signedUpAt);
		assertThat(tokens.refreshToken()).isNotBlank();
		assertThat(loginService.login(EMAIL, PASSWORD).accessToken()).isNotBlank();
	}

	@ParameterizedTest
	@ValueSource(strings = {"a1b가가가가가가가가가가가가가가가가가가가가가가가", "a1bc😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀",
		"a1가가가가가가가가가가가가가가가가가😀bcdcccccccccccc"})
	@DisplayName("영문·숫자에 한글·이모지를 섞은 UTF-8 72바이트 비밀번호로 가입하면 그 비밀번호로 로그인되고, 뒤에 글자를 더한 비밀번호는 AUTH_LOGIN_FAILED다")
	void signsUpWithSeventyTwoBytePassword(String password) {
		assertThat(password.getBytes(StandardCharsets.UTF_8)).hasSize(72);

		signupService.signup(new EmailSignup(verify(EMAIL), password, "투자자1"));

		assertThat(loginService.login(EMAIL, password).accessToken()).isNotBlank();
		BusinessException longer = catchThrowableOfType(BusinessException.class,
			() -> loginService.login(EMAIL, password + "c"));
		assertThat(longer.getErrorCode()).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
	}

	@ParameterizedTest
	@ValueSource(strings = {"abc1234", "12345678", "abcdefgh", "USER@example.com",
		"a1bcd😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀",
		"a1bc" + "가가가가가가가가가가가가가가가가가가가가가가가"})
	@DisplayName("비밀번호 규칙에 맞지 않거나(UTF-8 73바이트 포함) 이메일과 같으면 INVALID_INPUT이고 가입하지 않는다")
	void rejectsInvalidPassword(String password) {
		String proof = verify(EMAIL);

		assertThat(signupFails(proof, password, "투자자1").getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
		assertThat(countMembers("투자자1")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {"a", "열한글자닉네임입니다요", "투자 왕"})
	@DisplayName("닉네임 규칙에 맞지 않으면 INVALID_INPUT이고 가입하지 않는다")
	void rejectsInvalidNickname(String nickname) {
		String proof = verify(EMAIL);

		assertThat(signupFails(proof, PASSWORD, nickname).getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
		assertThat(countLocalAccounts(EMAIL)).isZero();
	}

	@Test
	@DisplayName("영문 대소문자만 다른 닉네임을 다른 회원이 쓰면 MEMBER_NICKNAME_DUPLICATED이고 가입하지 않는다")
	void rejectsDuplicatedNickname() {
		memberService.createEmailMember(new NewEmailMember("other@example.com", PASSWORD, "Etf투자", "v1"));
		String proof = verify(EMAIL);

		assertThat(signupFails(proof, PASSWORD, "etf투자").getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED);
		assertThat(countLocalAccounts(EMAIL)).isZero();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"unknown-proof"})
	@DisplayName("증표가 없거나 모르는 증표면 AUTH_VERIFICATION_PROOF_EXPIRED다")
	void rejectsMissingProof(String proof) {
		assertThat(signupFails(proof, PASSWORD, "투자자1").getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@DisplayName("증표를 받고 30분이 지나면 AUTH_VERIFICATION_PROOF_EXPIRED다")
	void rejectsExpiredProof() {
		String proof = verify(EMAIL);
		clock.advance(Duration.ofMinutes(30));

		assertThat(signupFails(proof, PASSWORD, "투자자1").getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
		assertThat(countMembers("투자자1")).isZero();
	}

	@Test
	@DisplayName("가입에 쓴 증표로 다시 가입하면 AUTH_VERIFICATION_PROOF_EXPIRED다")
	void rejectsUsedProof() {
		String proof = verify(EMAIL);
		signupService.signup(new EmailSignup(proof, PASSWORD, "투자자1"));

		assertThat(signupFails(proof, PASSWORD, "투자자2").getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("닉네임 중복이나 비밀번호 규칙으로 가입이 실패해도 30분 안이면 같은 증표로 다시 가입할 수 있다")
	void retriesWithSameProofAfterFailure() {
		String email = "retry@example.com";
		try {
			memberService.createEmailMember(new NewEmailMember("taken@example.com", PASSWORD, "선점닉", "v1"));
			String proof = verify(email);

			assertThat(signupFails(proof, PASSWORD, "선점닉").getErrorCode())
				.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED);
			assertThat(signupFails(proof, "short1", "재시도닉").getErrorCode())
				.isEqualTo(CommonErrorCode.INVALID_INPUT);
			clock.advance(Duration.ofMinutes(29));

			assertThat(signupService.signup(new EmailSignup(proof, PASSWORD, "재시도닉")).accessToken()).isNotBlank();
			assertThat(countLocalAccounts(email)).isOne();
		} finally {
			JdbcTemplate jdbc = new JdbcTemplate(dataSource);
			jdbc.update("DELETE FROM member WHERE nickname IN ('선점닉', '재시도닉')");
			jdbc.update("DELETE FROM email_verification WHERE email = ?", email);
		}
	}

	/** 코드를 보내고 맞혀 인증 증표를 받는다 */
	private String verify(String email) {
		emailVerificationService.send(email);
		return emailVerificationService.confirm(email, mailSender.lastCode());
	}

	private BusinessException signupFails(String proof, String password, String nickname) {
		return catchThrowableOfType(BusinessException.class,
			() -> signupService.signup(new EmailSignup(proof, password, nickname)));
	}

	private int countMembers(String nickname) {
		return new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM member WHERE nickname = ?",
			Integer.class, nickname);
	}

	private int countLocalAccounts(String email) {
		return new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM local_account WHERE email = ?",
			Integer.class, email);
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties(JwtProperties.class)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}

		@Bean
		FakeAuthMailSender mailSender() {
			return new FakeAuthMailSender();
		}

		/** 테스트를 빠르게 하려고 BCrypt 비용만 낮춘다 */
		@Bean
		PasswordEncoder passwordEncoder() {
			return PasswordEncoderConfig.bcrypt(4);
		}
	}
}
