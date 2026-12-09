package com.ssafy.etf.auth;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 처음 들어온 카카오 사용자의 회원번호를 동의 화면까지 들고 있는 가입용 쿠키 (인증 설계 04).
 * 서명한 값이라 바꿔 보낼 수 없고, 10분이 지나면 쓸 수 없다.
 */
@Component
class KakaoSignupCookie {

	static final String NAME = "kakaoSignup";
	static final Duration TTL = Duration.ofMinutes(10);
	private static final String USE = "signup";
	private static final String KAKAO_USER_ID_CLAIM = "kakaoUserId";

	private final SignedCookieToken token;

	KakaoSignupCookie(JwtProperties properties, Clock clock) {
		this.token = new SignedCookieToken(properties, clock);
	}

	ResponseCookie issue(String kakaoUserId) {
		return cookie(token.issue(USE, Map.of(KAKAO_USER_ID_CLAIM, kakaoUserId), TTL), TTL);
	}

	ResponseCookie expired() {
		return cookie("", Duration.ZERO);
	}

	/** 쿠키가 없거나 위조·만료됐으면 비어 있다. */
	Optional<String> kakaoUserId(String value) {
		return token.verify(value, USE).map(claims -> {
			try {
				return claims.getStringClaim(KAKAO_USER_ID_CLAIM);
			} catch (ParseException ex) {
				return null;
			}
		});
	}

	private static ResponseCookie cookie(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
			.httpOnly(true).secure(true).sameSite("Strict").path(RefreshTokenCookie.PATH).maxAge(maxAge).build();
	}
}
