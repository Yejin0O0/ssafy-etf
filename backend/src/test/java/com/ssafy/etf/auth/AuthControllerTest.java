package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.member.NicknameAvailability;
import com.ssafy.etf.member.NicknameUnavailableReason;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(AuthController.class)
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private MemberService memberService;
	@MockitoBean
	private LoginService loginService;

	@Test
	@DisplayName("로그인하면 Access를 본문에, Refresh를 세션 쿠키로 준다")
	void loginSetsRefreshCookieAndReturnsAccessToken() throws Exception {
		given(loginService.login("user@example.com", "password1!")).willReturn(new LoginTokens("access", "refresh"));

		mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"password\":\"password1!\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").value("access"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
				org.hamcrest.Matchers.startsWith("refreshToken=refresh"), containsString("HttpOnly"))));
	}

	@Test
	@DisplayName("로그인 실패는 401 AUTH_LOGIN_FAILED 오류 응답이고 쿠키를 주지 않는다")
	void loginFailedReturns401Problem() throws Exception {
		given(loginService.login(anyString(), anyString()))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED, "불일치"));

		mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"password\":\"wrong\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("AUTH_LOGIN_FAILED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	@Test
	@DisplayName("잠긴 이메일의 로그인은 429 AUTH_LOGIN_LOCKED 오류 응답이다")
	void loginLockedReturns429Problem() throws Exception {
		given(loginService.login(anyString(), anyString()))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_LOGIN_LOCKED, "잠김"));

		mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"password\":\"password1!\"}"))
			.andExpect(status().isTooManyRequests())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("AUTH_LOGIN_LOCKED"));
	}

	@Test
	@DisplayName("이메일이나 비밀번호가 비어 있으면 400 INVALID_INPUT이고 로그인을 시도하지 않는다")
	void loginRejectsBlankEmail() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\" \",\"password\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		then(loginService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("320자를 넘는 이메일은 400 INVALID_INPUT이고 로그인을 시도하지 않는다")
	void loginRejectsTooLongEmail() throws Exception {
		String email = "a".repeat(309) + "@example.com";

		mockMvc.perform(post("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password1!\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		then(loginService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("재발급하면 새 Access를 본문에, 새 Refresh를 세션 쿠키(HttpOnly, Secure, SameSite=Strict)로 준다")
	void refreshesTokens() throws Exception {
		given(loginTokenService.refresh("old-refresh")).willReturn(new LoginTokens("new-access", "new-refresh"));

		mockMvc.perform(post("/api/v1/auth/refresh")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "old-refresh")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").value("new-access"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
				org.hamcrest.Matchers.startsWith("refreshToken=new-refresh"), containsString("Path=/api/v1/auth"),
				containsString("HttpOnly"), containsString("Secure"), containsString("SameSite=Strict"),
				not(containsString("Max-Age")), not(containsString("Expires")))));
	}

	@Test
	@DisplayName("Refresh 쿠키가 없으면 401 AUTH_REFRESH_INVALID")
	void rejectsMissingRefreshCookie() throws Exception {
		given(loginTokenService.refresh(null))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_REFRESH_INVALID, "없음"));

		mockMvc.perform(post("/api/v1/auth/refresh"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("AUTH_REFRESH_INVALID"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	@Test
	@DisplayName("만료된 Access를 함께 보내도 재발급은 막지 않는다")
	void refreshIgnoresExpiredAccessToken() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.refresh("old-refresh")).willReturn(new LoginTokens("new-access", "new-refresh"));

		mockMvc.perform(post("/api/v1/auth/refresh")
			.header(HttpHeaders.AUTHORIZATION, "Bearer expired")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "old-refresh")))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("닉네임 사용 가능 여부: 쓸 수 있으면 available true, Etf가 있으면 etf는 DUPLICATED")
	void checksNicknameAvailability() throws Exception {
		given(memberService.checkNickname("투자자")).willReturn(NicknameAvailability.AVAILABLE);
		given(memberService.checkNickname("etf"))
			.willReturn(NicknameAvailability.unavailable(NicknameUnavailableReason.DUPLICATED));

		mockMvc.perform(get("/api/v1/auth/nicknames/availability").param("nickname", "투자자"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.available").value(true))
			.andExpect(jsonPath("$.reason").isEmpty());
		mockMvc.perform(get("/api/v1/auth/nicknames/availability").param("nickname", "etf"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.available").value(false))
			.andExpect(jsonPath("$.reason").value("DUPLICATED"));
	}

	@Test
	@DisplayName("로그아웃하면 Refresh 쿠키와 Access의 로그인 묶음을 끝내고 204와 만료된 Refresh 쿠키를 준다")
	void logoutRevokesFamilyAndExpiresCookie() throws Exception {
		given(loginTokenService.authenticate("access"))
			.willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));

		mockMvc.perform(post("/api/v1/auth/logout")
			.header(HttpHeaders.AUTHORIZATION, "Bearer access")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "refresh")))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(org.hamcrest.Matchers.startsWith("refreshToken=;"),
				containsString("Max-Age=0"), containsString("Path=/api/v1/auth"), containsString("HttpOnly"),
				containsString("Secure"), containsString("SameSite=Strict"))));
		then(loginTokenService).should().logout("refresh", "family");
	}

	@Test
	@DisplayName("교차 사이트 로그아웃은 204만 주고 쿠키와 로그인 묶음을 바꾸지 않는다")
	void crossSiteLogoutHasNoSideEffects() throws Exception {
		mockMvc.perform(post("/api/v1/auth/logout")
			.header("Sec-Fetch-Site", "cross-site")
			.header("Sec-Fetch-Mode", "navigate"))
			.andExpect(status().isNoContent())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		mockMvc.perform(post("/api/v1/auth/logout")
			.header("Sec-Fetch-Site", "cross-site")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "refresh")))
			.andExpect(status().isNoContent())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		then(loginTokenService).should(never()).logout(any(), any());
	}

	@Test
	@DisplayName("Fetch Metadata가 없어도 다른 Origin의 로그아웃은 쿠키와 로그인 묶음을 바꾸지 않는다")
	void crossOriginLogoutHasNoSideEffects() throws Exception {
		for (String origin : new String[] {"https://other.example", "http://localhost:5173", "null"}) {
			mockMvc.perform(post("/api/v1/auth/logout")
				.header(HttpHeaders.ORIGIN, origin))
				.andExpect(status().isNoContent())
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		}
		then(loginTokenService).should(never()).logout(any(), any());
	}

	@Test
	@DisplayName("같은 출처의 로그아웃은 쿠키를 만료시키고 로그인 묶음을 끝낸다")
	void sameOriginLogoutStillWorks() throws Exception {
		mockMvc.perform(post("/api/v1/auth/logout")
			.header("Sec-Fetch-Site", "same-origin")
			.header(HttpHeaders.ORIGIN, "http://localhost")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "refresh")))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
		then(loginTokenService).should().logout("refresh", null);
	}

	@Test
	@DisplayName("동일 출처 Fetch Metadata는 HTTPS 프록시가 내부 HTTP로 전달해도 정상 로그아웃한다")
	void sameOriginLogoutBehindProxyStillWorks() throws Exception {
		mockMvc.perform(post("/api/v1/auth/logout")
			.header("Sec-Fetch-Site", "same-origin")
			.header(HttpHeaders.ORIGIN, "https://guide.example")
			.cookie(new jakarta.servlet.http.Cookie("refreshToken", "refresh")))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
		then(loginTokenService).should().logout("refresh", null);
	}

	@Test
	@DisplayName("로그인하지 않았거나 이미 끝난 Access로 로그아웃해도 204다")
	void logoutWithoutLoginSucceeds() throws Exception {
		given(loginTokenService.authenticate("revoked"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝난 묶음"));

		mockMvc.perform(post("/api/v1/auth/logout"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
		mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer revoked"))
			.andExpect(status().isNoContent());
		then(loginTokenService).should(times(2)).logout(null, null);
	}

	@Test
	@DisplayName("nickname 파라미터가 없으면 400 INVALID_INPUT")
	void requiresNicknameParam() throws Exception {
		mockMvc.perform(get("/api/v1/auth/nicknames/availability"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[0].field").value("nickname"));
	}
}
