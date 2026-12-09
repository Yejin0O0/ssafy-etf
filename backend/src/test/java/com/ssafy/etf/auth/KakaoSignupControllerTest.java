package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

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
	private static final String BODY = "{\"signupAttemptId\":\"%s\",\"nickname\":\"투자자1\","
		+ "\"agreedToTerms\":true,\"agreedToPrivacy\":true,\"agreedToAge14\":true}";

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

		Cookie cookie = cookie("7400001");

		mockMvc.perform(post(SIGNUP).cookie(cookie).contentType(MediaType.APPLICATION_JSON)
			// 본문에 회원번호를 넣어도 쓰지 않는다
			.content(body(cookie).replace("{", "{\"kakaoUserId\":\"9999999\",")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").value("access"))
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE, hasItems(
				org.hamcrest.Matchers.startsWith("refreshToken=refresh"),
				allOf(org.hamcrest.Matchers.startsWith(cookie.getName() + "=;"), containsString("Max-Age=0")))));
	}

	@Test
	@DisplayName("이전 가입 응답은 다른 가입 시도의 쿠키를 지우지 않는다")
	void signupResponseOnlyExpiresItsOwnCookie() throws Exception {
		Cookie first = cookie("7400001");
		Cookie second = cookie("7400002");
		given(signupService.signupWithKakao("7400001", "투자자1")).willReturn(new LoginTokens("access", "refresh"));
		mockMvc.perform(post(SIGNUP).cookie(first, second).contentType(MediaType.APPLICATION_JSON).content(body(first)))
			.andExpect(status().isCreated())
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
				hasItem(org.hamcrest.Matchers.startsWith(first.getName() + "=;"))))
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
				not(hasItem(org.hamcrest.Matchers.startsWith(second.getName() + "=")))));
		mockMvc.perform(get(SIGNUP).cookie(second).param("attemptId", attemptId(second)))
			.andExpect(status().isOk()).andExpect(jsonPath("$.signupAttemptId").value(attemptId(second)));
	}

	@Test
	@DisplayName("가입용 쿠키가 있으면 확인 요청에 이번 가입 시도 번호를 준다. 회원번호는 주지 않는다")
	void confirmsPendingSignup() throws Exception {
		Cookie cookie = cookie("7400001");

		mockMvc.perform(get(SIGNUP).param("attemptId", attemptId(cookie)).cookie(cookie))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.signupAttemptId").value(attemptId(cookie)))
			.andExpect(content().string(not(containsString("7400001"))));
	}

	@Test
	@DisplayName("첫 확인 전에 다른 콜백이 쿠키를 교체하면 동의 화면을 열지 않는다")
	void rejectsOtherAttemptBeforeFirstGet() throws Exception {
		Cookie first = cookie("7400001");
		Cookie second = cookie("7400002");
		assertExpired(get(SIGNUP).param("attemptId", attemptId(first)).cookie(second));
		mockMvc.perform(get(SIGNUP).param("attemptId", attemptId(second)).cookie(second))
			.andExpect(status().isOk()).andExpect(jsonPath("$.signupAttemptId").value(attemptId(second)));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("동의 화면을 연 뒤 다른 카카오 로그인이 가입용 쿠키를 바꿨으면 410이고 가입하지 않는다")
	void rejectsConsentFromAnotherAttempt() throws Exception {
		Cookie first = cookie("7400001");
		Cookie second = cookie("7400002");

		assertExpired(post(SIGNUP).cookie(second).contentType(MediaType.APPLICATION_JSON).content(body(first)));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("가입용 쿠키가 없거나 위조됐으면 410 AUTH_KAKAO_SIGNUP_EXPIRED이고 가입하지 않는다")
	void rejectsMissingOrForgedCookie() throws Exception {
		Cookie original = cookie("7400001");
		Cookie forged = new Cookie(original.getName(), original.getValue() + "x");
		// 같은 키로 서명한 Access 토큰도 가입용 쿠키로 쓸 수 없다
		Cookie accessToken = new Cookie(original.getName(),
			accessTokenProvider.issue(1L, com.ssafy.etf.member.MemberRole.USER, "family"));

		String body = body(original);

		assertExpired(post(SIGNUP).contentType(MediaType.APPLICATION_JSON).content(body));
		assertExpired(post(SIGNUP).cookie(forged).contentType(MediaType.APPLICATION_JSON).content(body));
		assertExpired(post(SIGNUP).cookie(accessToken).contentType(MediaType.APPLICATION_JSON).content(body));
		assertExpired(get(SIGNUP));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("가입용 쿠키는 10분이 지나면 쓸 수 없다")
	void expiresAfterTenMinutes() throws Exception {
		Cookie cookie = cookie("7400001");
		String body = body(cookie);
		clock.advance(Duration.ofMinutes(10));

		assertExpired(post(SIGNUP).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content(body));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@ParameterizedTest
	@ValueSource(strings = {"agreedToTerms", "agreedToPrivacy", "agreedToAge14"})
	@DisplayName("필수 동의 중 하나라도 false면 400 INVALID_INPUT이고 가입하지 않는다")
	void rejectsMissingConsent(String consent) throws Exception {
		Cookie cookie = cookie("7400001");

		mockMvc.perform(post(SIGNUP).cookie(cookie).contentType(MediaType.APPLICATION_JSON)
			.content(body(cookie).replace("\"" + consent + "\":true", "\"" + consent + "\":false")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		then(signupService).should(never()).signupWithKakao(any(), any());
	}

	@Test
	@DisplayName("닉네임이 겹치면 409이고 가입용 쿠키는 남아 다시 시도할 수 있다")
	void keepsCookieOnDuplicatedNickname() throws Exception {
		given(signupService.signupWithKakao(any(), any()))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "중복"));

		Cookie cookie = cookie("7400001");

		mockMvc.perform(post(SIGNUP).cookie(cookie).contentType(MediaType.APPLICATION_JSON).content(body(cookie)))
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
		String attemptId = UUID.randomUUID().toString();
		return new Cookie(KakaoSignupCookie.name(attemptId), signupCookie.issue(kakaoUserId, attemptId).getValue());
	}

	private String attemptId(Cookie cookie) {
		return signupCookie.pending(cookie.getValue()).orElseThrow().attemptId();
	}

	private String body(Cookie cookie) {
		return BODY.formatted(attemptId(cookie));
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
