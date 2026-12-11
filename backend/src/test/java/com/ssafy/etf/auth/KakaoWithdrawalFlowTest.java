package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.time.Clock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberDeletion;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.member.MemberWithdrawalService;
import com.ssafy.etf.member.NewKakaoMember;
import com.ssafy.etf.support.DbTest;

/**
 * 카카오 계정 탈퇴를 실제 DB와 가짜 카카오 서버로 확인한다 (MVP-A06, #139).
 */
@DbTest
@Import({MemberWithdrawalService.class, MemberDeletion.class, KakaoUnlinkClient.class, MemberService.class,
	LoginTokenService.class, AccessTokenProvider.class, MyBatisRefreshTokenStore.class, PasswordEncoderConfig.class,
	KakaoWithdrawalFlowTest.Config.class})
class KakaoWithdrawalFlowTest {
	private static final String ADMIN_KEY = "test-admin-key-not-real";
	private static final String KAKAO_ID = "7400901";
	private static final FakeKakaoServer KAKAO = new FakeKakaoServer();

	@Autowired
	private MemberService members;
	@Autowired
	private MemberWithdrawalService withdrawal;
	@Autowired
	private LoginTokenService tokens;
	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void kakaoProperties(DynamicPropertyRegistry registry) {
		registry.add("auth.kakao.admin-key", () -> ADMIN_KEY);
		registry.add("auth.kakao.unlink-uri", () -> KAKAO.url("/v1/user/unlink"));
	}

	@BeforeEach
	void setUp() {
		KAKAO.reset();
	}

	@Test
	@DisplayName("카카오 회원은 비밀번호 없이 탈퇴하고, 국내 데이터를 지운 뒤 카카오 연결 끊기를 요청한다")
	void withdrawsKakaoMemberAndRequestsUnlink() {
		long id = members.createKakaoMember(new NewKakaoMember(KAKAO_ID, "카카오탈퇴", "v1"));
		long other = members.createKakaoMember(new NewKakaoMember("7400902", "카카오유지", "v1"));
		LoginTokens browser = tokens.issue(id, MemberRole.USER);
		jdbc.update("INSERT INTO follow VALUES (?, ?, CURRENT_TIMESTAMP(6))", id, other);

		withdrawal.withdraw(id, null);

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM social_account WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_session WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow", Integer.class)).isZero();
		assertThatThrownBy(() -> tokens.authenticate(browser.accessToken())).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> tokens.refresh(browser.refreshToken())).isInstanceOf(BusinessException.class);
		assertThat(KAKAO.unlinkRequests()).singleElement().satisfies(request -> {
			assertThat(request.authorization()).isEqualTo("KakaoAK " + ADMIN_KEY);
			assertThat(request.body()).contains("target_id=" + KAKAO_ID);
		});
		assertThat(members.getMyInfo(other).nickname()).isEqualTo("카카오유지");
	}

	@Test
	@DisplayName("카카오 연결 끊기가 실패해도 국내 삭제는 완료된다")
	void keepsDomesticDeletionWhenUnlinkFails() {
		long id = members.createKakaoMember(new NewKakaoMember(KAKAO_ID, "카카오실패", "v1"));
		KAKAO.failUnlink();

		withdrawal.withdraw(id, null);

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(KAKAO.unlinkRequests()).hasSize(1);
	}

	@Test
	@DisplayName("탈퇴한 카카오 사용자는 카카오 계정으로 찾을 수 없어 다시 로그인하면 동의 화면부터 시작하고, 같은 닉네임으로 다시 가입할 수 있다")
	void withdrawnKakaoUserStartsFromConsent() {
		long id = members.createKakaoMember(new NewKakaoMember(KAKAO_ID, "다시가입", "v1"));

		withdrawal.withdraw(id, null);

		// 콜백은 이 조회가 비어 있으면 동의 화면으로 보낸다 (KakaoLoginTest.sendsNewUserToConsent)
		assertThat(members.findKakaoMember(KAKAO_ID)).isEmpty();
		assertThat(members.createKakaoMember(new NewKakaoMember(KAKAO_ID, "다시가입", "v1"))).isNotEqualTo(id);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("국내 삭제가 실패하면 모두 되돌리고 카카오 연결 끊기를 요청하지 않는다")
	void rollsBackAndSkipsUnlinkWhenDeletionFails() {
		long id = members.createKakaoMember(new NewKakaoMember("7400903", "카카오롤백", "v1"));
		jdbc.execute("CREATE TABLE kakao_withdrawal_delete_blocker (member_id BIGINT PRIMARY KEY, "
			+ "FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE RESTRICT)");
		jdbc.update("INSERT INTO kakao_withdrawal_delete_blocker VALUES (?)", id);
		try {
			assertThatThrownBy(() -> withdrawal.withdraw(id, null))
				.isInstanceOf(org.springframework.dao.DataAccessException.class);
			assertThat(members.findKakaoMember("7400903")).isPresent();
			assertThat(KAKAO.unlinkRequests()).isEmpty();
		} finally {
			jdbc.execute("DROP TABLE kakao_withdrawal_delete_blocker");
			withdrawal.withdraw(id, null);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties({JwtProperties.class, KakaoProperties.class})
	static class Config {
		@Bean
		Clock clock() {
			return Clock.systemUTC();
		}
	}
}
