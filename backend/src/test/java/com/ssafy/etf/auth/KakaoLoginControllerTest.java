package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.ssafy.etf.member.KakaoMember;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.support.ApiSliceTest;
import com.ssafy.etf.support.MutableClock;

import jakarta.servlet.http.Cookie;

@ApiSliceTest(KakaoLoginController.class)
@Import({KakaoLoginCookie.class, KakaoSignupCookie.class, KakaoLoginControllerTest.Config.class})
class KakaoLoginControllerTest {

	private static final String LOGIN = "/api/v1/auth/kakao/login";
	private static final String A = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
	private static final String B = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private KakaoLoginCookie loginCookie;
	@Autowired
	private KakaoSignupCookie signupCookie;
	@Autowired
	private LoginTokenService loginTokenService;
	@Autowired
	private MutableClock clock;
	@MockitoBean
	private MemberService memberService;

	@Test
	@DisplayName("로그인용 쿠키의 회원에게 Access와 Refresh를 주고 로그인용 쿠키를 지운다")
	void logsInWithCookie() throws Exception {
		given(memberService.findKakaoMember("7400001"))
			.willReturn(Optional.of(new KakaoMember(74L, MemberRole.USER)));
		given(loginTokenService.issue(74L, MemberRole.USER)).willReturn(new LoginTokens("access", "refresh-74"));

		mockMvc.perform(post(LOGIN).param("attemptId", A).cookie(cookie("7400001")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").value("access"))
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE, hasItems(
				org.hamcrest.Matchers.startsWith("refreshToken=refresh-74"),
				allOf(org.hamcrest.Matchers.startsWith("kakaoLogin_" + A + "=;"), containsString("Max-Age=0")))));
	}

	@Test
	@DisplayName("로그인용 쿠키가 없거나 위조됐거나 가입용 쿠키면 401 AUTH_OAUTH_FAILED다")
	void rejectsMissingOrForgedCookie() throws Exception {
		Cookie forged = new Cookie(KakaoLoginCookie.name(A), cookie("7400001").getValue() + "x");
		Cookie signup = new Cookie(KakaoLoginCookie.name(A), signupCookie.issue("7400001", A).getValue());

		assertRefused(post(LOGIN));
		assertRefused(post(LOGIN).param("attemptId", A).cookie(forged));
		assertRefused(post(LOGIN).param("attemptId", A).cookie(signup));
	}

	@Test
	@DisplayName("이전 시도의 완료 응답은 새 시도의 쿠키를 지우지 않는다")
	void doesNotDeleteOtherAttemptCookie() throws Exception {
		given(memberService.findKakaoMember("7400001")).willReturn(Optional.of(new KakaoMember(74L, MemberRole.USER)));
		given(loginTokenService.issue(74L, MemberRole.USER)).willReturn(new LoginTokens("access", "refresh"));
		Cookie newer = new Cookie(KakaoLoginCookie.name(B), loginCookie.issue("7400002", B).getValue());
		mockMvc.perform(post(LOGIN).param("attemptId", A).cookie(cookie("7400001"), newer))
			.andExpect(status().isOk())
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
				hasItem(org.hamcrest.Matchers.startsWith(KakaoLoginCookie.name(A) + "=;"))))
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
				not(hasItem(org.hamcrest.Matchers.startsWith(KakaoLoginCookie.name(B) + "=")))));
	}

	@Test
	@DisplayName("다른 콜백의 쿠키로 로그인하지 않는다")
	void rejectsOtherAttempt() throws Exception {
		assertRefused(post(LOGIN).param("attemptId", B).cookie(cookie("7400001")));
	}

	@Test
	@DisplayName("로그인용 쿠키는 1분이 지나면 쓸 수 없다")
	void expiresAfterOneMinute() throws Exception {
		Cookie cookie = cookie("7400001");
		clock.advance(Duration.ofMinutes(1));

		assertRefused(post(LOGIN).param("attemptId", A).cookie(cookie));
	}

	@Test
	@DisplayName("그사이 회원이 없어졌으면 로그인하지 않는다")
	void rejectsWithdrawnMember() throws Exception {
		given(memberService.findKakaoMember("7400001")).willReturn(Optional.empty());

		assertRefused(post(LOGIN).param("attemptId", A).cookie(cookie("7400001")));
	}

	private void assertRefused(MockHttpServletRequestBuilder request) throws Exception {
		mockMvc.perform(request)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_OAUTH_FAILED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		then(loginTokenService).should(never()).issue(anyLong(), any());
	}

	private Cookie cookie(String kakaoUserId) {
		return new Cookie(KakaoLoginCookie.name(A), loginCookie.issue(kakaoUserId, A).getValue());
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2026-12-09T00:00:00Z"));
		}
	}
}
