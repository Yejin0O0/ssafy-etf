package com.ssafy.etf.auth;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import com.ssafy.etf.member.MemberService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 카카오에서 돌아온 뒤 FE 화면으로 보낸다 (MVP-A01·A02, 인증 설계 04). 돌아갈 곳은 FE가 들고 있어 여기서 다루지 않는다.
 * 카카오 회원번호는 로그에 남기지 않는다.
 */
class KakaoLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

	private static final Logger LOG = LoggerFactory.getLogger(KakaoLoginHandler.class);
	private static final String LOGGED_IN = "/auth/callback";
	private static final String CONSENT = "/signup/kakao";
	private static final String LOGIN = "/login";
	private static final String LOGIN_FAILED = "/login?error=AUTH_OAUTH_FAILED";

	private final MemberService memberService;
	private final KakaoLoginCookie loginCookie;
	private final KakaoSignupCookie signupCookie;

	KakaoLoginHandler(MemberService memberService, KakaoLoginCookie loginCookie, KakaoSignupCookie signupCookie) {
		this.memberService = memberService;
		this.loginCookie = loginCookie;
		this.signupCookie = signupCookie;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
		Authentication authentication) {
		String kakaoUserId = authentication.getName();
		try {
			if (memberService.findKakaoMember(kakaoUserId).isEmpty()) {
				String attemptId = UUID.randomUUID().toString();
				response.addHeader(HttpHeaders.SET_COOKIE, signupCookie.issue(kakaoUserId, attemptId).toString());
				redirect(response, CONSENT + "?attemptId=" + attemptId);
				return;
			}
			// Refresh는 FE가 세션 잠금 안에서 부르는 로그인 마무리 요청에서 준다 (KakaoLoginController)
			String attemptId = UUID.randomUUID().toString();
			response.addHeader(HttpHeaders.SET_COOKIE, loginCookie.issue(kakaoUserId, attemptId).toString());
			// 이 콜백 요청에 있던 이전 가입용 쿠키만 지운다. 이후 다른 탭에서 발급한 쿠키는 건드리지 않는다
			if (request.getCookies() != null) {
				for (Cookie cookie : request.getCookies()) {
					String name = cookie.getName();
					if (name.startsWith(KakaoSignupCookie.NAME_PREFIX)) {
						String pendingAttempt = name.substring(KakaoSignupCookie.NAME_PREFIX.length());
						if (KakaoLoginCookie.validAttemptId(pendingAttempt)) {
							response.addHeader(HttpHeaders.SET_COOKIE, signupCookie.expired(pendingAttempt).toString());
						}
					}
				}
			}
			redirect(response, LOGGED_IN + "?attemptId=" + attemptId);
		} catch (RuntimeException ex) {
			// 브라우저 이동 중이라 오류 본문 대신 로그인 화면에서 안내한다. 메시지에 회원번호가 섞일 수 있어 종류만 남긴다
			LOG.error("카카오 로그인 처리 실패: {}", ex.getClass().getName());
			redirect(response, LOGIN_FAILED);
		}
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
		AuthenticationException exception) throws IOException {
		String errorCode = exception instanceof OAuth2AuthenticationException oauth
			? oauth.getError().getErrorCode() : exception.getClass().getSimpleName();
		if (OAuth2ErrorCodes.ACCESS_DENIED.equals(errorCode)) {
			redirect(response, LOGIN);
			return;
		}
		LOG.warn("카카오 로그인 실패: {}", errorCode);
		redirect(response, LOGIN_FAILED);
	}

	/**
	 * 상대 주소 그대로 보낸다. {@code sendRedirect}는 BE가 받은 Host(개발 프록시 뒤에서는 8080)로 절대 주소를 만든다.
	 */
	private static void redirect(HttpServletResponse response, String path) {
		response.setStatus(HttpServletResponse.SC_FOUND);
		response.setHeader(HttpHeaders.LOCATION, path);
	}
}
