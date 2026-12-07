package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.exception.BusinessException;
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
			return new BCryptPasswordEncoder(4);
		}
	}
}
