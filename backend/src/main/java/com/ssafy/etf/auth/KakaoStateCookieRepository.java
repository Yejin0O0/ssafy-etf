package com.ssafy.etf.auth;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.web.util.WebUtils;

import com.nimbusds.jwt.JWTClaimsSet;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 카카오에 다녀오는 동안 위조 방지 값(state)을 서명한 쿠키에 둔다 (인증 설계 04). 세션을 쓰지 않는다.
 * 카카오에서 돌아오는 이동은 다른 사이트에서 시작하므로 {@code SameSite=Lax}다.
 */
class KakaoStateCookieRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

	static final String NAME = "kakaoOAuthState";
	private static final Duration TTL = Duration.ofMinutes(10);
	private static final String USE = "oauth_state";

	private final SignedCookieToken token;
	private final ClientRegistrationRepository registrations;

	KakaoStateCookieRepository(JwtProperties properties, Clock clock, ClientRegistrationRepository registrations) {
		this.token = new SignedCookieToken(properties, clock);
		this.registrations = registrations;
	}

	/** 쿠키가 없거나 위조·만료됐거나, 돌아온 state가 쿠키의 값과 다르면 {@code null}이다. */
	@Override
	public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
		Cookie cookie = WebUtils.getCookie(request, NAME);
		String returnedState = request.getParameter(OAuth2ParameterNames.STATE);
		if (cookie == null || returnedState == null) {
			return null;
		}
		return token.verify(cookie.getValue(), USE)
			.map(claims -> toAuthorizationRequest(claims))
			.filter(saved -> returnedState.equals(saved.getState()))
			.orElse(null);
	}

	@Override
	public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request,
		HttpServletResponse response) {
		if (authorizationRequest == null) {
			expire(response);
			return;
		}
		Map<String, String> claims = new HashMap<>();
		claims.put(OAuth2ParameterNames.STATE, authorizationRequest.getState());
		claims.put(OAuth2ParameterNames.REDIRECT_URI, authorizationRequest.getRedirectUri());
		claims.put(OAuth2ParameterNames.REGISTRATION_ID,
			authorizationRequest.getAttribute(OAuth2ParameterNames.REGISTRATION_ID));
		String codeVerifier = authorizationRequest.getAttribute(PkceParameterNames.CODE_VERIFIER);
		if (codeVerifier != null) {
			claims.put(PkceParameterNames.CODE_VERIFIER, codeVerifier);
		}
		addCookie(response, token.issue(USE, claims, TTL), TTL);
	}

	@Override
	public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
		HttpServletResponse response) {
		OAuth2AuthorizationRequest saved = loadAuthorizationRequest(request);
		// 맞지 않는 콜백은 진행 중인 로그인의 쿠키를 지우지 않는다
		if (saved != null) {
			expire(response);
		}
		return saved;
	}

	private OAuth2AuthorizationRequest toAuthorizationRequest(JWTClaimsSet claims) {
		try {
			String registrationId = claims.getStringClaim(OAuth2ParameterNames.REGISTRATION_ID);
			var registration = registrations.findByRegistrationId(registrationId);
			String codeVerifier = claims.getStringClaim(PkceParameterNames.CODE_VERIFIER);
			return OAuth2AuthorizationRequest.authorizationCode()
				.authorizationUri(registration.getProviderDetails().getAuthorizationUri())
				.clientId(registration.getClientId())
				.redirectUri(claims.getStringClaim(OAuth2ParameterNames.REDIRECT_URI))
				.state(claims.getStringClaim(OAuth2ParameterNames.STATE))
				.attributes(attributes -> {
					attributes.put(OAuth2ParameterNames.REGISTRATION_ID, registrationId);
					if (codeVerifier != null) {
						attributes.put(PkceParameterNames.CODE_VERIFIER, codeVerifier);
					}
				})
				.build();
		} catch (ParseException ex) {
			throw new IllegalStateException("서명한 state 쿠키의 형식이 올바르지 않습니다.", ex);
		}
	}

	private static void expire(HttpServletResponse response) {
		addCookie(response, "", Duration.ZERO);
	}

	private static void addCookie(HttpServletResponse response, String value, Duration maxAge) {
		response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(NAME, value)
			.httpOnly(true).secure(true).sameSite("Lax").path(RefreshTokenCookie.PATH).maxAge(maxAge)
			.build().toString());
	}
}
