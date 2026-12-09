package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.member.NewEmailMember;
import com.ssafy.etf.member.Terms;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 카카오 가입과 카카오 계정 조회를 실제 테이블로 확인한다 (MVP-A01·A02, Issue #74).
 */
@DbTest
@Import({SignupService.class, EmailVerificationService.class, MemberService.class, LoginTokenService.class,
	AccessTokenProvider.class, MyBatisRefreshTokenStore.class, KakaoSignupFlowTest.Config.class})
class KakaoSignupFlowTest {

	private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");
	private static final String KAKAO_ID = "test-kakao-74";

	@Autowired
	private SignupService signupService;
	@Autowired
	private MemberService memberService;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("카카오 가입은 카카오 계정을 만들고 약관 버전·동의 시각을 저장한 뒤 바로 로그인 상태로 만든다")
	void signsUpWithKakao() {
		assertThat(memberService.findKakaoMember(KAKAO_ID)).isEmpty();

		LoginTokens tokens = signupService.signupWithKakao(KAKAO_ID, "카카오74");

		long memberId = loginTokenService.authenticate(tokens.accessToken()).memberId();
		Map<String, Object> member = new JdbcTemplate(dataSource).queryForMap(
			"SELECT m.nickname, m.terms_version, sa.provider, sa.provider_user_id FROM member m "
				+ "JOIN social_account sa ON sa.member_id = m.id WHERE m.id = ?",
			memberId);
		assertThat(member).containsEntry("nickname", "카카오74")
			.containsEntry("terms_version", Terms.CURRENT_VERSION)
			.containsEntry("provider", "KAKAO")
			.containsEntry("provider_user_id", KAKAO_ID);
		Timestamp agreedAt = new JdbcTemplate(dataSource).queryForObject(
			"SELECT terms_agreed_at FROM member WHERE id = ?", Timestamp.class, memberId);
		assertThat(agreedAt.toInstant()).isEqualTo(NOW);
		assertThat(memberService.findKakaoMember(KAKAO_ID))
			.hasValueSatisfying(found -> assertThat(found.memberId()).isEqualTo(memberId));
	}

	@Test
	@DisplayName("같은 이메일의 이메일 계정이 있어도 카카오 계정은 별도 회원으로 만들어진다")
	void keepsKakaoAccountSeparateFromEmailAccount() {
		long emailMemberId = memberService.createEmailMember(
			new NewEmailMember("same74@example.com", "password1!", "메일74", "v1"));

		LoginTokens tokens = signupService.signupWithKakao(KAKAO_ID, "카카오74");

		assertThat(loginTokenService.authenticate(tokens.accessToken()).memberId()).isNotEqualTo(emailMemberId);
	}

	@Test
	@DisplayName("이미 가입한 카카오 회원번호로 다시 가입하면 MEMBER_KAKAO_ACCOUNT_DUPLICATED다")
	void rejectsSecondSignupOfSameKakaoUser() {
		signupService.signupWithKakao(KAKAO_ID, "카카오74");

		assertThatThrownBy(() -> signupService.signupWithKakao(KAKAO_ID, "다른닉74"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode())
				.isEqualTo(MemberErrorCode.MEMBER_KAKAO_ACCOUNT_DUPLICATED));
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties(JwtProperties.class)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}

		@Bean
		FakeAuthMailSender mailSender() {
			return new FakeAuthMailSender();
		}

		@Bean
		PasswordEncoder passwordEncoder() {
			return new BCryptPasswordEncoder(4);
		}
	}
}
