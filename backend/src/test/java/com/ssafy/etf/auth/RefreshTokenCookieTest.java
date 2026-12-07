package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RefreshTokenCookieTest {

	@Test
	@DisplayName("Refresh 쿠키는 Expires·Max-Age가 없는 세션 쿠키이고 HttpOnly, Secure, SameSite=Strict다")
	void isStrictSessionCookie() {
		String header = RefreshTokenCookie.of("token-value").toString();

		assertThat(header).startsWith("refreshToken=token-value")
			.contains("Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict")
			.doesNotContain("Max-Age", "Expires");
	}
}
