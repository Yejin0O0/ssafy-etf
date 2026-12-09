package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.support.ApiSliceTest;
import com.ssafy.etf.support.MutableClock;

import jakarta.servlet.http.Cookie;

@ApiSliceTest(KakaoSignupController.class)
@Import({KakaoSignupCookie.class, KakaoSignupControllerTest.Config.class})
class KakaoSignupControllerTest {

	private static final String SIGNUP = "/api/v1/auth/kakao/signup";
	private static final String BODY = "{\"nickname\":\"투자자1\",\"agreedToTerms\":true,"
		+ "\"agreedToPrivacy\":true,\"agreedToAge14\":true}";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private KakaoSignupCookie signupCookie;
	@Autowired
	private AccessTokenProvider accessTokenProvider;
	@Autowired
	private MutableClock clock;
	@MockitoBean
	private SignupService signupService;

	@Test
	@DisplayName("가입용 쿠키의 회원번호로 가입해 201과 로그인 토큰을 주고 가입용 쿠키를 지운다")
	void signsUpWithCookieKakaoUserId() throws Exception {
		given(signupService.signupWithKakao("7400001", "투자자1")).willReturn(new LoginTokens("access", "refresh"));

		mockMvc.perform(post(SIGNUP).cookie(cookie("7400001")).contentType(MediaType.APPLICATION_JSON)
			// 본문에 회원번호를 넣어도 쓰지 않는다
			.content(BODY.replace("{", "{\"kakaoUserId\":\"9999999\",")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").value("access"))
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE, hasItems(
				org.hamcrest.Matchers.startsWith("refreshToken=refresh"),
				allOf(org.hamcrest.Matchers.startsWith("kakaoSignup=;"), containsString("Max-Age=0")))));
	}

	@Test
	@DisplayName("가입용 쿠키가 있으면 확인 요청에 204를 준다")
	void confirmsPendingSignup() throws Exception {
		mockMvc.perform(get(SIGNUP).cookie(cookie("7400001"))).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("가입용 쿠키가 없거나 위조됐으면 410 AUTH_KAKAO_SIGNUP_EXPIRED이고 가입하지 않는다")
	void rejectsMissingOrForgedCookie() throws Exception {
		Cookie forged = new Cookie("kakaoSignup", cookie("7400001").getValue() + "x");
		// 같은 키로 서명한 Access 토큰도 가입용 쿠키로 쓸 수 없다
		Cookie accessToken = new Cookie("kakaoSignup",
			accessTokenProvider.issue(1L, com.ssafy.etf.member.MemberRole.USER, "family"));

		assertExpired(post(SIGNUP).contentType(MediaType.APPLICATION_JSON).content(BODY));
		assertExpired(post(SIGNUP).cookie(forged).contentType(MediaType.APPLICATION_JSON).content(BODY));
		assertExpired(post(SIGNUP).cookie(accessToken).contentType(MediaType.APPLICATION_JSON).content(BODY));
		assertExpired(get(SIGNUP));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("가입용 쿠키는 10분이 지나면 쓸 수 없다")
	void expiresAfterTenMinutes() throws Exception {
		Cookie cookie = cookie("7400001");
		clock.advance(Duration.ofMinutes(10));

		assertExpired(post(SIGNUP).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content(BODY));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@ParameterizedTest
	@ValueSource(strings = {"agreedToTerms", "agreedToPrivacy", "agreedToAge14"})
	@DisplayName("필수 동의 중 하나라도 false면 400 INVALID_INPUT이고 가입하지 않는다")
	void rejectsMissingConsent(String consent) throws Exception {
		mockMvc.perform(post(SIGNUP).cookie(cookie("7400001")).contentType(MediaType.APPLICATION_JSON)
			.content(BODY.replace("\"" + consent + "\":true", "\"" + consent + "\":false")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("닉네임이 겹치면 409이고 가입용 쿠키는 남아 다시 시도할 수 있다")
	void keepsCookieOnDuplicatedNickname() throws Exception {
		given(signupService.signupWithKakao(any(), any()))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "중복"));

		mockMvc.perform(post(SIGNUP).cookie(cookie("7400001")).contentType(MediaType.APPLICATION_JSON).content(BODY))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("MEMBER_NICKNAME_DUPLICATED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	private void assertExpired(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
		throws Exception {
		mockMvc.perform(request)
			.andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("AUTH_KAKAO_SIGNUP_EXPIRED"));
	}

	private Cookie cookie(String kakaoUserId) {
		return new Cookie("kakaoSignup", signupCookie.issue(kakaoUserId).getValue());
	}

	@TestConfiguration(proxyBeanMethods = false)
	@Import(AccessTokenProvider.class)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2026-12-09T00:00:00Z"));
		}
	}
}
