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

	static final String NAME_PREFIX = "kakaoSignup_";
	static final Duration TTL = Duration.ofMinutes(10);
	private static final String USE = "signup";
	private static final String KAKAO_USER_ID_CLAIM = "kakaoUserId";
	private static final String ATTEMPT_ID_CLAIM = "attemptId";

	private final SignedCookieToken token;

	KakaoSignupCookie(JwtProperties properties, Clock clock) {
		this.token = new SignedCookieToken(properties, clock);
	}

	ResponseCookie issue(String kakaoUserId, String attemptId) {
		Map<String, String> claims = Map.of(KAKAO_USER_ID_CLAIM, kakaoUserId,
			ATTEMPT_ID_CLAIM, attemptId);
		return cookie(attemptId, token.issue(USE, claims, TTL), TTL);
	}

	ResponseCookie expired(String attemptId) {
		return cookie(attemptId, "", Duration.ZERO);
	}

	/** 쿠키가 없거나 위조·만료됐으면 비어 있다. */
	Optional<Pending> pending(String value) {
		return token.verify(value, USE).map(claims -> {
			try {
				return new Pending(claims.getStringClaim(KAKAO_USER_ID_CLAIM),
					claims.getStringClaim(ATTEMPT_ID_CLAIM));
			} catch (ParseException ex) {
				return null;
			}
		});
	}

	/** 가입을 기다리는 카카오 인증. 시도 번호는 동의 화면이 어느 인증을 보고 있는지 가린다. */
	record Pending(String kakaoUserId, String attemptId) {
	}

	static String name(String attemptId) {
		return NAME_PREFIX + attemptId;
	}

	private static ResponseCookie cookie(String attemptId, String value, Duration maxAge) {
		return ResponseCookie.from(name(attemptId), value)
			.httpOnly(true).secure(true).sameSite("Strict").path(RefreshTokenCookie.PATH).maxAge(maxAge).build();
	}
}
