package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.auth.AccessTokenProvider;
import com.ssafy.etf.auth.JwtProperties;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.auth.LoginTokens;
import com.ssafy.etf.auth.MyBatisRefreshTokenStore;
import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;

@DbTest
@Import({MemberWithdrawalService.class, MemberService.class, LoginTokenService.class,
	AccessTokenProvider.class, MyBatisRefreshTokenStore.class, PasswordEncoderConfig.class,
	MemberWithdrawalFlowTest.Config.class})
class MemberWithdrawalFlowTest {
	@Autowired
	private MemberService members;
	@Autowired
	private MemberWithdrawalService withdrawal;
	@Autowired
	private LoginTokenService tokens;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("탈퇴하면 양방향 팔로우와 토큰을 삭제하고 글·댓글과 다른 회원을 보존한다")
	void deletesRelationsAndTokensButPreservesContentAndOtherMember() {
		long id = members.createEmailMember(new NewEmailMember("leave@example.com", "secret123", "탈퇴회원", "v1"));
		long other = members.createEmailMember(new NewEmailMember("stay@example.com", "secret123", "유지회원", "v1"));
		LoginTokens browserA = tokens.issue(id, MemberRole.USER);
		LoginTokens browserB = tokens.issue(id, MemberRole.USER);
		LoginTokens otherBrowser = tokens.issue(other, MemberRole.USER);
		jdbc.update("INSERT INTO follow VALUES (?, ?, CURRENT_TIMESTAMP(6)), (?, ?, CURRENT_TIMESTAMP(6))", id, other,
			other, id);
		jdbc.update("INSERT INTO post (member_id, title, content) VALUES (?, '보존할글', '본문')", id);
		Long post = jdbc.queryForObject("SELECT id FROM post WHERE member_id = ?", Long.class, id);
		jdbc.update("INSERT INTO comment (post_id, member_id, content) VALUES (?, ?, '보존할댓글')", post, id);
		jdbc.update("INSERT INTO login_failure VALUES (?, 5, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))",
			"leave@example.com");
		jdbc.update(
			"INSERT INTO email_verification (email, code_hash, fail_count, sent_at, expires_at) "
				+ "VALUES (?, ?, 0, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))",
			"leave@example.com", "0".repeat(64));
		withdrawal.withdraw(id, "secret123");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM local_account WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_session WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_token WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow", Integer.class)).isZero();
		assertThat(
			jdbc.queryForObject("SELECT COUNT(*) FROM login_failure WHERE email = 'leave@example.com'", Integer.class))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_verification WHERE email = 'leave@example.com'",
			Integer.class)).isZero();
		assertThat(
			jdbc.queryForObject("SELECT content FROM post WHERE id = ? AND member_id IS NULL", String.class, post))
			.isEqualTo("본문");
		assertThat(jdbc.queryForObject("SELECT content FROM comment WHERE post_id = ? AND member_id IS NULL",
			String.class, post)).isEqualTo("보존할댓글");
		for (LoginTokens old : new LoginTokens[] {browserA, browserB}) {
			assertThatThrownBy(() -> tokens.authenticate(old.accessToken())).isInstanceOf(BusinessException.class);
			assertThatThrownBy(() -> tokens.refresh(old.refreshToken())).isInstanceOf(BusinessException.class);
		}
		assertThat(tokens.authenticate(otherBrowser.accessToken()).memberId()).isEqualTo(other);
		assertThat(members.createEmailMember(new NewEmailMember("leave@example.com", "secret123", "탈퇴회원", "v1")))
			.isNotEqualTo(id);
	}

	@Test
	@DisplayName("가입 규칙의 최대 길이인 64코드 포인트 비밀번호로 가입한 회원은 탈퇴할 수 있다")
	void withdrawsMemberWithSixtyFourCodePointPassword() {
		String ascii = "a1" + "b".repeat(62);
		String emoji = "a1" + "b".repeat(61) + "😀";
		assertThat(emoji.length()).isEqualTo(65);
		String[][] cases = {{"ascii64@example.com", ascii, "아스키회원"}, {"emoji64@example.com", emoji, "이모지회원"}};
		for (String[] given : cases) {
			long id = members.createEmailMember(new NewEmailMember(given[0], given[1], given[2], "v1"));
			withdrawal.withdraw(id, given[1]);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		}
	}

	@Test
	@DisplayName("영문·숫자에 한글·이모지를 섞은 UTF-8 72바이트 비밀번호로 가입한 회원은 그 비밀번호로 탈퇴할 수 있다")
	void withdrawsMemberWithSeventyTwoBytePassword() {
		String[][] cases = {{"mixed72@example.com", "a1" + "가".repeat(17) + "😀" + "bcd" + "c".repeat(12), "혼합72"},
			{"hangul72@example.com", "a1b" + "가".repeat(23), "한글72"},
			{"emoji72@example.com", "a1bc" + "😀".repeat(17), "이모지72"}};
		for (String[] given : cases) {
			assertThat(given[1].getBytes(StandardCharsets.UTF_8)).hasSize(72);
			long id = members.createEmailMember(new NewEmailMember(given[0], given[1], given[2], "v1"));
			withdrawal.withdraw(id, given[1]);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		}
	}

	@Test
	@DisplayName("UTF-8 72바이트 비밀번호 뒤에 글자를 더한 비밀번호는 MEMBER_WITHDRAWAL_PASSWORD_MISMATCH이고 삭제하지 않는다")
	void rejectsPasswordDifferingOnlyAfter72Bytes() {
		String password = "a1b" + "가".repeat(23);
		long id = members.createEmailMember(new NewEmailMember("keep72@example.com", password, "보존72", "v1"));

		for (String longer : new String[] {password + "x", password + "😀"}) {
			BusinessException ex = catchThrowableOfType(BusinessException.class,
				() -> withdrawal.withdraw(id, longer));
			assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		}
		assertThat(members.getMyInfo(id).email()).isEqualTo("keep72@example.com");
	}

	@Test
	@DisplayName("틀린 비밀번호와 카카오 계정은 삭제하지 않는다")
	void wrongPasswordAndKakaoAccountArePreserved() {
		long id = members.createEmailMember(new NewEmailMember("keep@example.com", "secret123", "보존회원", "v1"));
		long kakao = members.createKakaoMember(new NewKakaoMember("test-kakao", "카카오회원", "v1"));
		assertThatThrownBy(() -> withdrawal.withdraw(id, "wrong123")).isInstanceOf(BusinessException.class);
		assertThatThrownBy(() -> withdrawal.withdraw(kakao, "secret123")).isInstanceOf(BusinessException.class);
		assertThat(members.getMyInfo(id).email()).isEqualTo("keep@example.com");
		assertThat(members.getMyInfo(kakao).loginType()).isEqualTo(LoginType.KAKAO);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("회원 삭제 SQL이 실패하면 먼저 지운 로그인 잠금도 롤백된다")
	void rollsBackDeletionWhenTransactionFails() {
		long id = members.createEmailMember(new NewEmailMember("rollback@example.com", "secret123", "롤백회원", "v1"));
		jdbc.update("INSERT INTO login_failure VALUES (?, 5, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))",
			"rollback@example.com");
		jdbc.execute("CREATE TABLE withdrawal_delete_blocker (member_id BIGINT PRIMARY KEY, "
			+ "FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE RESTRICT)");
		jdbc.update("INSERT INTO withdrawal_delete_blocker VALUES (?)", id);
		try {
			assertThatThrownBy(() -> withdrawal.withdraw(id, "secret123"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_failure WHERE email = 'rollback@example.com'",
				Integer.class)).isEqualTo(1);
			assertThat(members.getMyInfo(id).email()).isEqualTo("rollback@example.com");
		} finally {
			jdbc.execute("DROP TABLE withdrawal_delete_blocker");
			withdrawal.withdraw(id, "secret123");
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	@EnableConfigurationProperties(JwtProperties.class)
	static class Config {
		@Bean
		Clock clock() {
			return Clock.systemUTC();
		}
	}
}
