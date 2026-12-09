package com.ssafy.etf.auth;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 카카오 인증을 마친 기존 회원을 로그인 요청까지 잠깐 들고 있는 로그인용 쿠키 (인증 설계 04).
 * 콜백이 Refresh를 바로 주지 않는 이유: 콜백은 화면 이동이라 FE의 세션 잠금 밖이고,
 * 진행 중인 재발급 응답이 새 Refresh 쿠키를 덮을 수 있다 (MVP-A02).
 */
@Component
class KakaoLoginCookie {

	static final String NAME_PREFIX = "kakaoLogin_";
	static final Duration TTL = Duration.ofMinutes(1);
	private static final String USE = "login";
	private static final String KAKAO_USER_ID_CLAIM = "kakaoUserId";
	private static final String ATTEMPT_ID_CLAIM = "attemptId";

	private final SignedCookieToken token;

	KakaoLoginCookie(JwtProperties properties, Clock clock) {
		this.token = new SignedCookieToken(properties, clock);
	}

	ResponseCookie issue(String kakaoUserId, String attemptId) {
		return cookie(attemptId,
			token.issue(USE, Map.of(KAKAO_USER_ID_CLAIM, kakaoUserId, ATTEMPT_ID_CLAIM, attemptId), TTL), TTL);
	}

	ResponseCookie expired(String attemptId) {
		return cookie(attemptId, "", Duration.ZERO);
	}

	/** 쿠키가 없거나 위조·만료됐으면 비어 있다. */
	Optional<String> kakaoUserId(String value, String attemptId) {
		return token.verify(value, USE).map(claims -> {
			try {
				return attemptId != null && attemptId.equals(claims.getStringClaim(ATTEMPT_ID_CLAIM))
					? claims.getStringClaim(KAKAO_USER_ID_CLAIM) : null;
			} catch (ParseException ex) {
				return null;
			}
		});
	}

	static boolean validAttemptId(String attemptId) {
		return attemptId != null
			&& attemptId.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
	}

	static String name(String attemptId) {
		return NAME_PREFIX + attemptId;
	}

	private static ResponseCookie cookie(String attemptId, String value, Duration maxAge) {
		return ResponseCookie.from(name(attemptId), value)
			.httpOnly(true).secure(true).sameSite("Strict").path(RefreshTokenCookie.PATH).maxAge(maxAge).build();
	}
}
