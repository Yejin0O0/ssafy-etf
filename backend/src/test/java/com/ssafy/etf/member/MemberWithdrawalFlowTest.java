package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.auth.AccessTokenProvider;
import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.JwtProperties;
import com.ssafy.etf.auth.KakaoProperties;
import com.ssafy.etf.auth.KakaoUnlinkCallbackController;
import com.ssafy.etf.auth.KakaoUnlinkCallbackService;
import com.ssafy.etf.auth.KakaoUnlinkClient;
import com.ssafy.etf.auth.LoginService;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.auth.LoginTokens;
import com.ssafy.etf.auth.MyBatisRefreshTokenStore;
import com.ssafy.etf.auth.PasswordAttempt;
import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;

@DbTest
@Import({MemberWithdrawalService.class, MemberDeletion.class, MemberService.class, LoginService.class,
	LoginTokenService.class,
	AccessTokenProvider.class, MyBatisRefreshTokenStore.class, PasswordEncoderConfig.class,
	MemberWithdrawalFlowTest.Config.class})
class MemberWithdrawalFlowTest {
	@Autowired
	private MemberService members;
	@Autowired
	private MemberWithdrawalService withdrawal;
	@Autowired
	private MemberDeletion deletion;
	@Autowired
	private LoginTokenService tokens;
	@Autowired
	private LoginService login;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private DataSource dataSource;
	@MockitoBean
	private KakaoUnlinkClient kakaoUnlink;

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
		jdbc.update("INSERT INTO login_failure VALUES (?, 4, NULL, CURRENT_TIMESTAMP(6))",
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
	@DisplayName("틀린 비밀번호와 비밀번호 누락은 이메일 계정을 삭제하지 않는다")
	void wrongOrMissingPasswordPreservesEmailAccount() {
		long id = members.createEmailMember(new NewEmailMember("keep@example.com", "secret123", "보존회원", "v1"));
		LoginTokens browser = tokens.issue(id, MemberRole.USER);
		assertThatThrownBy(() -> withdrawal.withdraw(id, "wrong123")).isInstanceOf(BusinessException.class);
		BusinessException missing = catchThrowableOfType(BusinessException.class, () -> withdrawal.withdraw(id, null));
		assertThat(missing.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
		assertThat(members.getMyInfo(id).email()).isEqualTo("keep@example.com");
		assertThat(tokens.authenticate(browser.accessToken()).memberId()).isEqualTo(id);
	}

	@Test
	@DisplayName("탈퇴하면 투자 성향 결과와 결과 이전 기록을 지우고 응답 로그는 사용자 ID만 비워 남긴다")
	void deletesRiskProfileResultsAndAnonymizesResponseLog() {
		long id = members.createEmailMember(new NewEmailMember("risk@example.com", "secret123", "성향회원", "v1"));
		jdbc.update("INSERT INTO risk_profile_result VALUES (?, 'SAFE', '1년 안', '반도체', JSON_OBJECT(), 1, "
			+ "CURRENT_TIMESTAMP(6), 1)", id);
		jdbc.update("INSERT INTO risk_profile_guest_result VALUES ('11111111-1111-1111-1111-111111111111', 'SAFE', "
			+ "'1년 안', '반도체', JSON_OBJECT(), 1, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6), ?, "
			+ "CURRENT_TIMESTAMP(6))", id);
		jdbc.update("INSERT INTO risk_profile_response_log (attempt_id, member_id, answers, profile_type, "
			+ "investment_period, interest_topic, risk_limit, question_version, entry_path, created_at) "
			+ "VALUES ('22222222-2222-2222-2222-222222222222', ?, JSON_OBJECT(), 'SAFE', '1년 안', '반도체', 2, 1, "
			+ "'HOME', CURRENT_TIMESTAMP(6))", id);

		withdrawal.withdraw(id, "secret123");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_result WHERE member_id = ?", Integer.class,
			id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result "
			+ "WHERE result_id = '11111111-1111-1111-1111-111111111111'", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_response_log "
			+ "WHERE attempt_id = '22222222-2222-2222-2222-222222222222' AND member_id IS NULL "
			+ "AND profile_type = 'SAFE'", Integer.class)).isEqualTo(1);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("회원 삭제 SQL이 실패하면 삭제는 모두 롤백되고, 맞힌 비밀번호로 지운 실패 기록은 지워진 채다")
	void rollsBackDeletionWhenTransactionFails() {
		long id = members.createEmailMember(new NewEmailMember("rollback@example.com", "secret123", "롤백회원", "v1"));
		jdbc.update("INSERT INTO login_failure VALUES (?, 4, NULL, CURRENT_TIMESTAMP(6))",
			"rollback@example.com");
		jdbc.execute("CREATE TABLE withdrawal_delete_blocker (member_id BIGINT PRIMARY KEY, "
			+ "FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE RESTRICT)");
		jdbc.update("INSERT INTO withdrawal_delete_blocker VALUES (?)", id);
		try {
			assertThatThrownBy(() -> withdrawal.withdraw(id, "secret123"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class);
			// 비밀번호 확인은 삭제와 다른 트랜잭션이라, 맞힌 비밀번호로 지운 실패 기록은 삭제가 실패해도 지워진 채다
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_failure WHERE email = 'rollback@example.com'",
				Integer.class)).isZero();
			assertThat(members.getMyInfo(id).email()).isEqualTo("rollback@example.com");
		} finally {
			jdbc.execute("DROP TABLE withdrawal_delete_blocker");
			withdrawal.withdraw(id, "secret123");
		}
	}

	@Test
	@DisplayName("탈퇴 확인 비밀번호를 5번 연속 틀리면 맞는 비밀번호도 MEMBER_WITHDRAWAL_LOCKED이고, 로그인도 잠긴다")
	void locksWithdrawalAndLoginAfterFiveWrongPasswords() {
		long id = members.createEmailMember(new NewEmailMember("lock@example.com", "secret123", "잠금회원", "v1"));
		for (int i = 0; i < 5; i++) {
			assertThat(withdrawFails(id, "wrong123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		}

		assertThat(withdrawFails(id, "secret123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_LOCKED);

		assertThat(members.getMyInfo(id).email()).isEqualTo("lock@example.com");
		assertThat(loginFails("lock@example.com", "secret123")).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
	}

	@Test
	@DisplayName("로그인이 잠긴 계정은 맞는 비밀번호로도 탈퇴 확인이 잠겨 있고 데이터를 지우지 않는다")
	void loginLockAlsoLocksWithdrawal() {
		long id = members.createEmailMember(new NewEmailMember("loginlock@example.com", "secret123", "로그인잠금", "v1"));
		for (int i = 0; i < 5; i++) {
			assertThat(loginFails("LoginLock@example.com", "wrong123")).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		}

		assertThat(withdrawFails(id, "secret123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_LOCKED);

		assertThat(members.getMyInfo(id).email()).isEqualTo("loginlock@example.com");
	}

	@Test
	@DisplayName("로그인 실패와 탈퇴 확인 실패는 합쳐 5번이면 잠긴다")
	void countsLoginAndWithdrawalFailuresTogether() {
		long id = members.createEmailMember(new NewEmailMember("mixed@example.com", "secret123", "합쳐세기", "v1"));
		for (int i = 0; i < 3; i++) {
			loginFails("mixed@example.com", "wrong123");
		}
		withdrawFails(id, "wrong123");
		withdrawFails(id, "wrong123");

		assertThat(loginFails("mixed@example.com", "secret123")).isEqualTo(AuthErrorCode.AUTH_LOGIN_LOCKED);
		assertThat(withdrawFails(id, "secret123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_LOCKED);
	}

	@Test
	@DisplayName("탈퇴 확인 비밀번호를 맞히면 실패 횟수를 지우고, 비밀번호 확인이 끝나 탈퇴한다")
	void correctPasswordClearsFailuresAndWithdraws() {
		long id = members.createEmailMember(new NewEmailMember("reset@example.com", "secret123", "초기화", "v1"));
		for (int i = 0; i < 4; i++) {
			withdrawFails(id, "wrong123");
		}
		assertThat(failCount("reset@example.com")).isEqualTo(4);

		withdrawal.withdraw(id, "secret123");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_failure WHERE email = 'reset@example.com'",
			Integer.class)).isZero();
	}

	@Test
	@DisplayName("탈퇴 확인 비밀번호를 맞히면 그전 로그인 실패 횟수도 지운다")
	void correctWithdrawalPasswordClearsLoginFailures() {
		long id = members.createEmailMember(new NewEmailMember("clear@example.com", "secret123", "로그인초기화", "v1"));
		for (int i = 0; i < 4; i++) {
			loginFails("clear@example.com", "wrong123");
		}
		// 탈퇴에 성공하면 회원과 함께 기록이 지워져 초기화를 따로 볼 수 없다. 탈퇴가 쓰는 같은 비밀번호 확인만 부른다
		assertThat(login.confirmPassword(Email.of("clear@example.com"), "secret123",
			jdbc.queryForObject("SELECT password_hash FROM local_account WHERE member_id = ?", String.class, id)))
			.isEqualTo(PasswordAttempt.MATCHED);

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_failure WHERE email = 'clear@example.com'",
			Integer.class)).isZero();
		for (int i = 0; i < 4; i++) {
			assertThat(loginFails("clear@example.com", "wrong123")).isEqualTo(AuthErrorCode.AUTH_LOGIN_FAILED);
		}
	}

	@Test
	@DisplayName("잠금 10분이 지나면 맞는 비밀번호로 탈퇴할 수 있다")
	void withdrawsAfterLockExpires() {
		long id = members.createEmailMember(new NewEmailMember("expired@example.com", "secret123", "잠금끝", "v1"));
		for (int i = 0; i < 5; i++) {
			withdrawFails(id, "wrong123");
		}
		jdbc.update("UPDATE login_failure SET locked_until = ? WHERE email = 'expired@example.com'",
			Timestamp.from(Instant.now().minusSeconds(1)));

		withdrawal.withdraw(id, "secret123");

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("탈퇴 확인 실패 기록은 오류 응답으로 롤백되지 않고 남는다")
	void keepsFailureRecordAfterMismatch() {
		long id = members.createEmailMember(new NewEmailMember("commit@example.com", "secret123", "실패기록", "v1"));
		try {
			assertThat(withdrawFails(id, "wrong123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
			assertThat(withdrawFails(id, "wrong123")).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);

			assertThat(failCount("commit@example.com")).isEqualTo(2);
			assertThat(members.getMyInfo(id).email()).isEqualTo("commit@example.com");
		} finally {
			withdrawal.withdraw(id, "secret123");
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 계정의 로그인이 실패 기록을 잡고 회원 행을 기다려도 탈퇴와 교착하지 않는다")
	void doesNotDeadlockWithConcurrentLogin() throws Exception {
		long id = members.createEmailMember(new NewEmailMember("race@example.com", "secret123", "동시요청", "v1"));
		jdbc.update("INSERT INTO login_failure VALUES ('race@example.com', 1, NULL, CURRENT_TIMESTAMP(6))");
		CompletableFuture<Void> withdrawn;
		// 로그인 순서를 흉내 낸다: 실패 기록 행을 잠근 뒤, 로그인 묶음을 만들 때처럼(FK) 회원 행을 공유 잠금으로 읽는다
		try (Connection login = dataSource.getConnection()) {
			login.setAutoCommit(false);
			try (PreparedStatement timeout = login.prepareStatement("SET SESSION innodb_lock_wait_timeout = 5");
				PreparedStatement failure = login.prepareStatement(
					"SELECT fail_count FROM login_failure WHERE email = 'race@example.com' FOR UPDATE")) {
				timeout.execute();
				failure.executeQuery().close();
			}
			withdrawn = CompletableFuture.runAsync(() -> withdrawal.withdraw(id, "secret123"));
			// 탈퇴가 실패 기록 행을 기다리기 시작할 때까지 둔다. 늦게 도달해도 테스트가 틀리게 실패하지는 않는다
			Thread.sleep(500);
			try (PreparedStatement member = login.prepareStatement("SELECT id FROM member WHERE id = ? FOR SHARE")) {
				member.setLong(1, id);
				member.executeQuery().close();
			}
			login.commit();
		}
		withdrawn.get(10, TimeUnit.SECONDS);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
	}

	@Test
	@DisplayName("비밀번호를 확인한 뒤 삭제 전에 비밀번호가 바뀌면 MEMBER_WITHDRAWAL_PASSWORD_MISMATCH이고 삭제하지 않는다")
	void rejectsWhenPasswordChangedAfterConfirmation() {
		long id = members.createEmailMember(new NewEmailMember("changed@example.com", "secret123", "바뀐비번", "v1"));
		String confirmed = deletion.confirmPassword(id, "secret123");
		jdbc.update("UPDATE local_account SET password_hash = 'changed-hash' WHERE member_id = ?", id);

		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> deletion.withdraw(id, confirmed));

		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		assertThat(members.getMyInfo(id).email()).isEqualTo("changed@example.com");
	}

	private Object withdrawFails(long id, String password) {
		return catchThrowableOfType(BusinessException.class, () -> withdrawal.withdraw(id, password)).getErrorCode();
	}

	private Object loginFails(String email, String password) {
		return catchThrowableOfType(BusinessException.class, () -> login.login(email, password)).getErrorCode();
	}

	private int failCount(String email) {
		return jdbc.queryForObject("SELECT fail_count FROM login_failure WHERE email = ?", Integer.class, email);
	}

	@Test
	@DisplayName("카카오 회원은 비밀번호 없이 탈퇴하고, 국내 데이터를 지운 뒤 카카오 연결 끊기를 요청한다")
	void withdrawsKakaoMemberAndRequestsUnlink() {
		long id = members.createKakaoMember(new NewKakaoMember("7400901", "카카오탈퇴", "v1"));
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
		then(kakaoUnlink).should().unlink(id, "7400901");
		assertThat(members.getMyInfo(other).nickname()).isEqualTo("카카오유지");
	}

	@Test
	@DisplayName("카카오 연결 끊기가 실패해도 국내 삭제는 완료된다")
	void keepsDomesticDeletionWhenUnlinkFails() {
		long id = members.createKakaoMember(new NewKakaoMember("7400901", "카카오실패", "v1"));
		// 연결 끊기 클라이언트는 실패를 예외 없이 false로 알린다 (KakaoUnlinkClientTest)
		given(kakaoUnlink.unlink(anyLong(), anyString())).willReturn(false);

		withdrawal.withdraw(id, null);

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		then(kakaoUnlink).should().unlink(id, "7400901");
	}

	@Test
	@DisplayName("탈퇴한 카카오 사용자는 카카오 계정으로 찾을 수 없어 다시 로그인하면 동의 화면부터 시작하고, 같은 닉네임으로 다시 가입할 수 있다")
	void withdrawnKakaoUserStartsFromConsent() {
		long id = members.createKakaoMember(new NewKakaoMember("7400901", "다시가입", "v1"));

		withdrawal.withdraw(id, null);

		// 콜백은 이 조회가 비어 있으면 동의 화면으로 보낸다 (KakaoLoginTest.sendsNewUserToConsent)
		assertThat(members.findKakaoMember("7400901")).isEmpty();
		assertThat(members.createKakaoMember(new NewKakaoMember("7400901", "다시가입", "v1"))).isNotEqualTo(id);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("카카오 회원의 국내 삭제가 실패하면 모두 되돌리고 카카오 연결 끊기를 요청하지 않는다")
	void rollsBackAndSkipsUnlinkWhenKakaoDeletionFails() {
		long id = members.createKakaoMember(new NewKakaoMember("7400903", "카카오롤백", "v1"));
		jdbc.execute("CREATE TABLE kakao_withdrawal_delete_blocker (member_id BIGINT PRIMARY KEY, "
			+ "FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE RESTRICT)");
		jdbc.update("INSERT INTO kakao_withdrawal_delete_blocker VALUES (?)", id);
		try {
			assertThatThrownBy(() -> withdrawal.withdraw(id, null))
				.isInstanceOf(org.springframework.dao.DataAccessException.class);
			assertThat(members.findKakaoMember("7400903")).isPresent();
			then(kakaoUnlink).shouldHaveNoInteractions();
		} finally {
			jdbc.execute("DROP TABLE kakao_withdrawal_delete_blocker");
			withdrawal.withdraw(id, null);
		}
	}

	@Test
	@DisplayName("카카오 연결 끊기 알림을 받으면 그 카카오 계정과 테스트 결과·관심 ETF·Refresh 토큰을 지우고 연결 끊기는 요청하지 않는다")
	void deletesKakaoMemberOnUnlinkNotice() {
		long id = members.createKakaoMember(new NewKakaoMember("7400911", "알림탈퇴", "v1"));
		long other = members.createKakaoMember(new NewKakaoMember("7400912", "알림유지", "v1"));
		LoginTokens browserA = tokens.issue(id, MemberRole.USER);
		LoginTokens browserB = tokens.issue(id, MemberRole.USER);
		LoginTokens otherBrowser = tokens.issue(other, MemberRole.USER);
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES ('A12345', '알림테스트ETF', 'LISTED', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))");
		jdbc.update("INSERT INTO interest_etf VALUES (?, 'A12345', CURRENT_TIMESTAMP(6)), "
			+ "(?, 'A12345', CURRENT_TIMESTAMP(6))", id, other);
		jdbc.update("INSERT INTO risk_profile_result VALUES (?, 'SAFE', '1년 안', '반도체', JSON_OBJECT(), 1, "
			+ "CURRENT_TIMESTAMP(6), 1)", id);

		assertThat(deletion.deleteKakaoMember("7400911", Instant.now())).isTrue();

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM social_account WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_result WHERE member_id = ?", Integer.class,
			id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM interest_etf WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_session WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_token WHERE member_id = ?", Integer.class, id))
			.isZero();
		for (LoginTokens old : new LoginTokens[] {browserA, browserB}) {
			assertThatThrownBy(() -> tokens.authenticate(old.accessToken())).isInstanceOf(BusinessException.class);
			assertThatThrownBy(() -> tokens.refresh(old.refreshToken())).isInstanceOf(BusinessException.class);
		}
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM interest_etf WHERE member_id = ?", Integer.class,
			other)).isEqualTo(1);
		assertThat(tokens.authenticate(otherBrowser.accessToken()).memberId()).isEqualTo(other);
		then(kakaoUnlink).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("같은 연결 끊기 알림을 두 번 받거나 없는 회원번호면 오류 없이 아무것도 지우지 않는다")
	void ignoresRepeatedOrUnknownUnlinkNotice() {
		long id = members.createKakaoMember(new NewKakaoMember("7400913", "두번알림", "v1"));
		long other = members.createKakaoMember(new NewKakaoMember("7400914", "남는회원", "v1"));

		assertThat(deletion.deleteKakaoMember("7400913", Instant.now())).isTrue();
		assertThat(deletion.deleteKakaoMember("7400913", Instant.now())).isFalse();
		assertThat(deletion.deleteKakaoMember("9999999", Instant.now())).isFalse();

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(members.getMyInfo(other).nickname()).isEqualTo("남는회원");
		then(kakaoUnlink).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("앱 안에서 먼저 탈퇴한 카카오 회원의 연결 끊기 알림은 오류 없이 끝난다")
	void ignoresUnlinkNoticeAfterInAppWithdrawal() {
		long id = members.createKakaoMember(new NewKakaoMember("7400915", "먼저탈퇴", "v1"));
		withdrawal.withdraw(id, null);

		assertThat(deletion.deleteKakaoMember("7400915", Instant.now())).isFalse();
	}

	@Test
	@DisplayName("알림을 받은 뒤 같은 카카오 계정으로 다시 가입한 회원은 늦게 처리된 알림으로 지우지 않는다")
	void keepsMemberLinkedAfterNoticeWasReceived() {
		Instant receivedAt = Instant.now();
		long rejoined = members.createKakaoMember(new NewKakaoMember("7400916", "다시가입함", "v1"));
		// 다시 가입한 시각을 알림 뒤로 분명히 둔다(같은 마이크로초 반올림을 피한다)
		jdbc.update("UPDATE social_account SET created_at = ? WHERE member_id = ?",
			Timestamp.from(receivedAt.plusSeconds(1)), rejoined);

		assertThat(deletion.deleteKakaoMember("7400916", receivedAt)).isFalse();

		assertThat(members.getMyInfo(rejoined).nickname()).isEqualTo("다시가입함");
	}

	@Test
	@DisplayName("카카오 형식의 POST 알림을 보내면 실제 DB에서 그 카카오 계정과 투자 성향 결과·Refresh 토큰이 지워진다")
	void deletesKakaoMemberFromKakaoFormatRequest() throws Exception {
		long id = members.createKakaoMember(new NewKakaoMember("7400917", "요청탈퇴", "v1"));
		long other = members.createKakaoMember(new NewKakaoMember("7400918", "요청유지", "v1"));
		LoginTokens browser = tokens.issue(id, MemberRole.USER);
		jdbc.update("INSERT INTO risk_profile_result VALUES (?, 'SAFE', '1년 안', '반도체', JSON_OBJECT(), 1, "
			+ "CURRENT_TIMESTAMP(6), 1)", id);
		// 보안 필터 통과와 헤더 확인은 KakaoUnlinkCallbackTest가 본다. 여기서는 요청 형식부터 실제 삭제까지 잇는다.
		// 새 DB 컨텍스트를 만들지 않으려고(테스트 MySQL 동시 연결 한도) 이 클래스 안에서 컨트롤러를 직접 올린다
		var properties = new KakaoProperties("", "", "", "", "", "", "test-admin-key", "");
		MockMvc mvc = MockMvcBuilders.standaloneSetup(new KakaoUnlinkCallbackController(
			new KakaoUnlinkCallbackService(properties, deletion, Clock.systemUTC()))).build();

		mvc.perform(
			post("/api/v1/auth/kakao/unlink-callback").header(HttpHeaders.AUTHORIZATION, "KakaoAK test-admin-key")
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.content("app_id=1234&user_id=7400917&referrer_type=UNLINK_FROM_APPS"))
			.andExpect(status().isOk());

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM member WHERE id = ?", Integer.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM social_account WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_result WHERE member_id = ?", Integer.class,
			id)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_token WHERE member_id = ?", Integer.class, id))
			.isZero();
		assertThatThrownBy(() -> tokens.refresh(browser.refreshToken())).isInstanceOf(BusinessException.class);
		assertThat(members.getMyInfo(other).nickname()).isEqualTo("요청유지");
		then(kakaoUnlink).shouldHaveNoInteractions();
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
