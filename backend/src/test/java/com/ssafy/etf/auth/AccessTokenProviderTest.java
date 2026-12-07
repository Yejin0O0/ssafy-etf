package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.MutableClock;

class AccessTokenProviderTest {

	private static final String SECRET = "test-only-jwt-secret-0123456789abcdef";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";

	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-07T00:00:00Z"));
	private final AccessTokenProvider provider = new AccessTokenProvider(new JwtProperties(SECRET), clock);

	@Test
	@DisplayName("발급한 Access 토큰에서 회원 ID, 역할, 로그인 묶음을 읽는다")
	void readsIssuedClaims() {
		String token = provider.issue(1L, MemberRole.USER, FAMILY_ID);

		assertThat(provider.parse(token)).isEqualTo(new AuthenticatedMember(1L, MemberRole.USER, FAMILY_ID));
	}

	@Test
	@DisplayName("Access 토큰에는 회원 ID·역할·로그인 묶음만 담고 개인정보는 담지 않는다")
	void containsNoPersonalInfo() {
		String payload = new String(Base64.getUrlDecoder().decode(
			provider.issue(1L, MemberRole.USER, FAMILY_ID).split("[.]")[1]), StandardCharsets.UTF_8);

		assertThat(payload).contains("\"sub\":\"1\"", "\"role\":\"USER\"", FAMILY_ID)
			.doesNotContain("email", "nickname");
	}

	@Test
	@DisplayName("30분이 지나면 AUTH_TOKEN_EXPIRED")
	void expiresAfterThirtyMinutes() {
		String token = provider.issue(1L, MemberRole.USER, FAMILY_ID);

		clock.advance(Duration.ofMinutes(29));
		assertThat(provider.parse(token).memberId()).isEqualTo(1L);
		clock.advance(Duration.ofMinutes(1));
		assertThatThrownBy(() -> provider.parse(token)).satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_EXPIRED));
	}

	@Test
	@DisplayName("서명이 다르거나 형식이 틀리면 AUTH_TOKEN_INVALID")
	void rejectsTamperedOrMalformedToken() {
		String token = provider.issue(1L, MemberRole.USER, FAMILY_ID);
		String otherKeyToken = new AccessTokenProvider(new JwtProperties(SECRET + "-other"), clock)
			.issue(1L, MemberRole.ADMIN, FAMILY_ID);
		String[] parts = token.split("[.]");
		String forgedPayload = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(
			"{\"sub\":\"2\",\"role\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8)) + "." + parts[2];

		assertThatThrownBy(() -> provider.parse(otherKeyToken)).satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
		assertThatThrownBy(() -> provider.parse(forgedPayload)).satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
		assertThatThrownBy(() -> provider.parse("not-a-jwt")).satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
	}

	@Test
	@DisplayName("서명 키가 32바이트보다 짧으면 시작하지 않는다")
	void rejectsShortSecret() {
		assertThatThrownBy(() -> new JwtProperties("short")).isInstanceOf(IllegalArgumentException.class);
	}

	static org.assertj.core.api.ThrowingConsumer<Throwable> hasCode(AuthErrorCode code) {
		return thrown -> assertThat(thrown).isInstanceOfSatisfying(BusinessException.class,
			ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}
}
