package com.ssafy.etf.auth;

import org.springframework.http.ResponseCookie;

/**
 * Refresh 토큰 쿠키 (인증 설계 02). Max-Age·Expires가 없는 세션 쿠키다. 서버 만료(7일)는 DB의 {@code expires_at}이 정한다.
 * {@code Secure}는 로컬에서도 둔다(Chrome은 {@code http://localhost}를 보안 출처로 본다).
 */
final class RefreshTokenCookie {

	static final String NAME = "refreshToken";
	static final String PATH = "/api/v1/auth";

	private RefreshTokenCookie() {
		// 인스턴스를 만들지 않는다
	}

	static ResponseCookie of(String refreshToken) {
		return ResponseCookie.from(NAME, refreshToken)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path(PATH)
			.build();
	}

	static ResponseCookie expired() {
		return ResponseCookie.from(NAME, "")
			.httpOnly(true).secure(true).sameSite("Strict").path(PATH).maxAge(0).build();
	}
}
