package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.net.URI;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import com.ssafy.etf.global.config.ClockConfig;
import com.ssafy.etf.global.health.HealthController;
import com.ssafy.etf.member.KakaoMember;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.support.ApiSliceTest;

import jakarta.servlet.http.Cookie;

/**
 * 카카오 로그인 시작과 콜백을 실제 보안 필터로 확인한다 (MVP-A01·A02, 인증 설계 04). 카카오는 가짜 서버가 대신한다.
 */
@ApiSliceTest(HealthController.class)
@Import({KakaoLoginConfig.class, ClockConfig.class})
class KakaoLoginTest {

	private static final String START = "/api/v1/auth/oauth2/authorization/kakao";
	private static final String CALLBACK = "/api/v1/auth/login/oauth2/code/kakao";
	private static final String STATE_COOKIE = "kakaoOAuthState";
	private static final String FAILED = "/login?error=AUTH_OAUTH_FAILED";
	private static final FakeKakaoServer KAKAO = new FakeKakaoServer();

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private KakaoSignupCookie signupCookie;
	@MockitoBean
	private MemberService memberService;

	@DynamicPropertySource
	static void kakaoProperties(DynamicPropertyRegistry registry) {
		registry.add("auth.kakao.client-id", () -> "test-rest-api-key");
		registry.add("auth.kakao.token-uri", () -> KAKAO.url("/oauth/token"));
		registry.add("auth.kakao.user-info-uri", () -> KAKAO.url("/v2/user/me"));
	}

	@BeforeEach
	void setUp() {
		KAKAO.reset();
	}

	@Test
	@DisplayName("시작 주소는 동의 항목 없이 카카오로 보내고 state를 SameSite=Lax 쿠키에 둔다. 세션은 만들지 않는다")
	void redirectsToKakaoWithStateCookie() throws Exception {
		var result = mockMvc.perform(get(START)).andReturn();
		MockHttpServletResponse response = result.getResponse();

		URI location = URI.create(response.getRedirectedUrl());
		var query = UriComponentsBuilder.fromUri(location).build().getQueryParams();
		assertThat(location.getHost()).isEqualTo("kauth.kakao.com");
		assertThat(query.getFirst("client_id")).isEqualTo("test-rest-api-key");
		assertThat(query.getFirst("redirect_uri")).contains("/api/v1/auth/login/oauth2/code/kakao");
		assertThat(query.getFirst("state")).isNotBlank();
		assertThat(query).doesNotContainKey("scope");
		assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
			.startsWith(STATE_COOKIE + "=").contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/api/v1/auth");
		assertThat(result.getRequest().getSession(false)).isNull();
	}

	@Test
	@DisplayName("기존 카카오 회원은 1분짜리 로그인용 쿠키를 받고 /auth/callback으로 간다. Refresh는 여기서 주지 않는다")
	void logsInExistingMember() throws Exception {
		given(memberService.findKakaoMember("7400001"))
			.willReturn(Optional.of(new KakaoMember(74L, MemberRole.USER)));
		Started started = start();

		String oldAttempt = java.util.UUID.randomUUID().toString();
		Cookie oldSignup = new Cookie(KakaoSignupCookie.name(oldAttempt),
			signupCookie.issue("7400002", oldAttempt).getValue());
		MockHttpServletResponse response = perform(callback(started).cookie(oldSignup).param("code", "auth-code"));

		assertThat(response.getRedirectedUrl()).startsWith("/auth/callback?attemptId=");
		// 콜백은 FE의 세션 잠금 밖이라, 진행 중인 재발급과 Refresh 쿠키를 두고 겹치지 않게 한다
		assertThat(response.getCookie("refreshToken")).isNull();
		then(loginTokenService).should(never()).issue(anyLong(), any());
		assertThat(response.getHeaders(HttpHeaders.SET_COOKIE))
			.anySatisfy(cookie -> assertThat(cookie).startsWith("kakaoLogin_")
				.contains("HttpOnly", "Secure", "SameSite=Strict", "Max-Age=60", "Path=/api/v1/auth"));
		assertThat(response.getCookie(STATE_COOKIE).getMaxAge()).isZero();
		// 앞서 동의 화면을 닫고 남은 가입용 쿠키는 로그인할 때 지운다
		assertThat(response.getCookie(KakaoSignupCookie.name(oldAttempt)).getMaxAge()).isZero();
		assertThat(KAKAO.tokenRequests()).singleElement().asString().contains("code=auth-code");
	}

	@Test
	@DisplayName("처음 들어온 회원은 10분짜리 가입용 쿠키를 받고 동의 화면으로 간다. 로그인하지 않는다")
	void sendsNewUserToConsent() throws Exception {
		given(memberService.findKakaoMember("7400001")).willReturn(Optional.empty());
		Started started = start();

		MockHttpServletResponse response = perform(callback(started).param("code", "auth-code"));

		assertThat(response.getRedirectedUrl()).startsWith("/signup/kakao?attemptId=");
		String attempt = UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build().getQueryParams()
			.getFirst("attemptId");
		assertThat(signupCookie.pending(response.getCookie(KakaoSignupCookie.name(attempt)).getValue()).orElseThrow()
			.attemptId()).isEqualTo(attempt);
		assertThat(response.getHeaders(HttpHeaders.SET_COOKIE))
			.anySatisfy(cookie -> assertThat(cookie).startsWith("kakaoSignup_")
				.contains("HttpOnly", "Secure", "SameSite=Strict", "Max-Age=600", "Path=/api/v1/auth"));
		assertThat(response.getCookie("refreshToken")).isNull();
		then(loginTokenService).should(never()).issue(anyLong(), any());
		then(memberService).should(never()).createKakaoMember(any());
	}

	@Test
	@DisplayName("state가 다르면 로그인하지 않고 카카오에 토큰을 요청하지 않는다")
	void rejectsMismatchedState() throws Exception {
		Started started = start();

		MockHttpServletResponse response = perform(get(CALLBACK).cookie(started.cookie())
			.param("code", "auth-code").param("state", "forged-state"));

		assertLoginRefused(response, FAILED);
		assertThat(KAKAO.tokenRequests()).isEmpty();
	}

	@Test
	@DisplayName("state 쿠키가 없거나 위조됐으면 로그인하지 않는다")
	void rejectsMissingOrForgedStateCookie() throws Exception {
		Started started = start();
		MockHttpServletRequestBuilder withoutCookie = get(CALLBACK).param("code", "c").param("state", started.state());
		Cookie forged = new Cookie(STATE_COOKIE, started.cookie().getValue() + "x");

		assertLoginRefused(perform(withoutCookie), FAILED);
		assertLoginRefused(perform(get(CALLBACK).cookie(forged).param("code", "c").param("state", started.state())),
			FAILED);
		assertThat(KAKAO.tokenRequests()).isEmpty();
	}

	@Test
	@DisplayName("카카오 인증 화면에서 취소하면 오류 코드 없이 로그인 화면으로 간다")
	void returnsToLoginQuietlyOnCancel() throws Exception {
		Started started = start();

		MockHttpServletResponse response = perform(callback(started).param("error", "access_denied"));

		assertLoginRefused(response, "/login");
	}

	@Test
	@DisplayName("취소가 아닌 카카오 오류는 AUTH_OAUTH_FAILED로 로그인 화면에 보낸다")
	void reportsKakaoError() throws Exception {
		assertLoginRefused(perform(callback(start()).param("error", "server_error")), FAILED);
	}

	@Test
	@DisplayName("토큰 교환이나 회원 확인이 실패하면 AUTH_OAUTH_FAILED다")
	void reportsTokenOrUserInfoFailure() throws Exception {
		KAKAO.failToken();
		assertLoginRefused(perform(callback(start()).param("code", "c")), FAILED);

		KAKAO.reset();
		KAKAO.failUserInfo();
		assertLoginRefused(perform(callback(start()).param("code", "c")), FAILED);
	}

	@Test
	@DisplayName("우리 쪽 로그인 처리가 실패해도 오류 화면 대신 AUTH_OAUTH_FAILED로 로그인 화면에 보낸다")
	void reportsInternalFailure() throws Exception {
		given(memberService.findKakaoMember("7400001")).willThrow(new IllegalStateException("db down"));

		assertLoginRefused(perform(callback(start()).param("code", "c")), FAILED);
	}

	private void assertLoginRefused(MockHttpServletResponse response, String redirectedTo) {
		assertThat(response.getRedirectedUrl()).isEqualTo(redirectedTo);
		assertThat(response.getCookie("refreshToken")).isNull();
		assertThat(response.getCookie("kakaoSignup")).isNull();
		assertThat(response.getCookie("kakaoLogin")).isNull();
		then(loginTokenService).should(never()).issue(anyLong(), any());
	}

	private Started start() throws Exception {
		MockHttpServletResponse response = perform(get(START));
		String state = UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build()
			.getQueryParams().getFirst("state");
		// 카카오는 받은 state를 디코딩한 값으로 돌려준다
		return new Started(java.net.URLDecoder.decode(state, java.nio.charset.StandardCharsets.UTF_8),
			response.getCookie(STATE_COOKIE));
	}

	private static MockHttpServletRequestBuilder callback(Started started) {
		return get(CALLBACK).cookie(started.cookie()).param("state", started.state());
	}

	private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request).andReturn().getResponse();
	}

	private record Started(String state, Cookie cookie) {
	}
}
