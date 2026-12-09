package com.ssafy.etf.auth;

import static com.ssafy.etf.auth.AccessTokenProviderTest.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;

import javax.sql.DataSource;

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

import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 로그인 토큰을 실제 테이블로 발급·재발급·종료한다 (인증 설계 02·03).
 */
@DbTest
@Import({LoginTokenService.class, AccessTokenProvider.class, MyBatisRefreshTokenStore.class,
	LoginTokenFlowTest.Config.class})
class LoginTokenFlowTest {

	private static final Instant START = Instant.parse("2026-12-07T00:00:00Z");

	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private RefreshTokenStore store;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private MutableClock clock;
	@Autowired
	private LoginTokenMapper loginTokenMapper;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("재발급하면 새 토큰을 주고, 새 Access로 인증된다")
	void refreshesAndAuthenticates() {
		long memberId = insertMember("투자자1");
		LoginTokens first = loginTokenService.issue(memberId, MemberRole.USER);

		clock.advance(Duration.ofMinutes(1));
		LoginTokens second = loginTokenService.refresh(first.refreshToken());

		assertThat(loginTokenService.authenticate(second.accessToken()).memberId()).isEqualTo(memberId);
		assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
	}

	@Test
	@DisplayName("계정의 모든 묶음을 끝내면 기존 Refresh는 AUTH_REFRESH_INVALID, 기존 Access는 AUTH_TOKEN_INVALID")
	void rejectsTokensAfterRevokingAllFamilies() {
		long memberId = insertMember("투자자1");
		LoginTokens browserA = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens browserB = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens otherMember = loginTokenService.issue(insertMember("투자자2"), MemberRole.USER);

		loginTokenService.revokeAllFamilies(memberId);

		for (LoginTokens tokens : new LoginTokens[] {browserA, browserB}) {
			assertThatThrownBy(() -> loginTokenService.refresh(tokens.refreshToken()))
				.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
			assertThatThrownBy(() -> loginTokenService.authenticate(tokens.accessToken()))
				.satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
		}
		assertThat(loginTokenService.authenticate(otherMember.accessToken())).isNotNull();
		assertThat(loginTokenService.refresh(otherMember.refreshToken())).isNotNull();
	}

	@Test
	@DisplayName("로그아웃하면 그 로그인 묶음의 Refresh는 AUTH_REFRESH_INVALID, Access는 AUTH_TOKEN_INVALID이고 다른 묶음은 유지된다")
	void logoutRevokesOnlyThatFamily() {
		long memberId = insertMember("투자자1");
		LoginTokens loggedOut = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens otherBrowser = loginTokenService.issue(memberId, MemberRole.USER);

		loginTokenService.logout(loggedOut.refreshToken(), null);

		assertThatThrownBy(() -> loginTokenService.refresh(loggedOut.refreshToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
		assertThatThrownBy(() -> loginTokenService.authenticate(loggedOut.accessToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
		assertThat(loginTokenService.authenticate(otherBrowser.accessToken())).isNotNull();
	}

	@Test
	@DisplayName("만료된 이전 Refresh로 로그아웃해도 회전한 유효 Refresh의 묶음은 유지된다")
	void expiredRefreshCannotLogoutRotatedFamily() {
		LoginTokens first = loginTokenService.issue(insertMember("투자자1"), MemberRole.USER);
		clock.advance(Duration.ofDays(6));
		LoginTokens rotated = loginTokenService.refresh(first.refreshToken());
		clock.advance(Duration.ofDays(1));

		loginTokenService.logout(first.refreshToken(), null);

		assertThat(loginTokenService.refresh(rotated.refreshToken())).isNotNull();
	}

	@Test
	@DisplayName("Refresh 없이 Access의 로그인 묶음만 알아도 그 묶음을 끝낸다")
	void logoutRevokesFamilyOfAccessToken() {
		long memberId = insertMember("투자자1");
		LoginTokens tokens = loginTokenService.issue(memberId, MemberRole.USER);
		String familyId = loginTokenService.authenticate(tokens.accessToken()).familyId();

		loginTokenService.logout(null, familyId);

		assertThatThrownBy(() -> loginTokenService.refresh(tokens.refreshToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
	}

	@Test
	@DisplayName("두 번 로그아웃하거나 없는·모르는 Refresh로 로그아웃해도 예외가 없다")
	void logoutIsIdempotent() {
		long memberId = insertMember("투자자1");
		LoginTokens tokens = loginTokenService.issue(memberId, MemberRole.USER);

		loginTokenService.logout(tokens.refreshToken(), null);

		assertThatCode(() -> {
			loginTokenService.logout(tokens.refreshToken(), null);
			loginTokenService.logout("unknown-refresh", null);
			loginTokenService.logout(null, null);
			loginTokenService.logout("", "unknown-family");
		}).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("회원 탈퇴용 삭제를 하면 묶음과 Refresh가 지워지고 기존 토큰은 거부된다")
	void deletesFamiliesOfMember() {
		long memberId = insertMember("투자자1");
		LoginTokens tokens = loginTokenService.issue(memberId, MemberRole.USER);

		loginTokenService.deleteAllFamilies(memberId);

		assertThat(loginTokenMapper.countFamiliesOf(memberId)).isZero();
		assertThatThrownBy(() -> loginTokenService.refresh(tokens.refreshToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
		assertThatThrownBy(() -> loginTokenService.authenticate(tokens.accessToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
	}

	@Test
	@DisplayName("10초 지나 다시 온 Refresh는 그 묶음만 끝내 그 묶음의 Access도 거부된다")
	void revokesOnlyReusedFamily() {
		long memberId = insertMember("투자자1");
		LoginTokens stolen = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens otherBrowser = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens rotated = loginTokenService.refresh(stolen.refreshToken());

		clock.advance(Duration.ofSeconds(10));

		assertThatThrownBy(() -> loginTokenService.refresh(stolen.refreshToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_REUSED));
		assertThatThrownBy(() -> loginTokenService.authenticate(rotated.accessToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
		assertThat(loginTokenService.authenticate(otherBrowser.accessToken())).isNotNull();
	}

	@Test
	@DisplayName("정리 작업은 만료된 Refresh, 끝난 지 30분 지난 묶음, Refresh가 남지 않은 활성 묶음을 지운다")
	void cleansUpExpiredTokensAndFamilies() {
		long memberId = insertMember("투자자1");
		LoginTokens expiring = loginTokenService.issue(memberId, MemberRole.USER);
		LoginTokens revoked = loginTokenService.issue(memberId, MemberRole.USER);
		String revokedFamily = loginTokenService.authenticate(revoked.accessToken()).familyId();
		store.revokeFamily(revokedFamily, clock.instant());

		clock.advance(Duration.ofDays(6));
		LoginTokens alive = loginTokenService.issue(memberId, MemberRole.USER);
		clock.advance(Duration.ofDays(1));

		loginTokenService.cleanUp();

		assertThat(loginTokenMapper.countFamiliesOf(memberId)).isEqualTo(1);
		assertThat(loginTokenService.refresh(alive.refreshToken())).isNotNull();
		assertThatThrownBy(() -> loginTokenService.refresh(expiring.refreshToken()))
			.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("재사용으로 끝낸 묶음은 AUTH_REFRESH_REUSED를 던진 뒤에도 커밋돼 남는다")
	void keepsRevocationAfterReuseError() {
		long memberId = insertMember("커밋확인");
		try {
			LoginTokens stolen = loginTokenService.issue(memberId, MemberRole.USER);
			String familyId = loginTokenService.authenticate(stolen.accessToken()).familyId();
			loginTokenService.refresh(stolen.refreshToken());
			clock.advance(Duration.ofSeconds(10));

			assertThatThrownBy(() -> loginTokenService.refresh(stolen.refreshToken()))
				.satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_REUSED));
			assertThat(store.isFamilyActive(familyId, memberId)).isFalse();
		} finally {
			// 트랜잭션 밖이라 직접 지운다. 회원을 지우면 묶음과 토큰도 함께 지워진다(ON DELETE CASCADE)
			new JdbcTemplate(dataSource).update("DELETE FROM member WHERE id = ?", memberId);
		}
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
	}
}
