package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberWithdrawalService;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(WithdrawalController.class)
class WithdrawalControllerTest {
	@Autowired
	private MockMvc mvc;
	@Autowired
	private LoginTokenService tokens;
	@MockitoBean
	private MemberWithdrawalService service;

	@Test
	@DisplayName("인증된 회원만 탈퇴시키고 같은 Path의 Refresh 쿠키를 만료시킨다")
	void deletesOnlyAuthenticatedMemberAndExpiresCookie() throws Exception {
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		mvc.perform(delete("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer access")
			.contentType("application/json").content("{\"password\":\"secret123\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(containsString("Max-Age=0"),
				containsString("Path=/api/v1/auth"), containsString("HttpOnly"), containsString("Secure"),
				containsString("SameSite=Strict"))));
		then(service).should().withdraw(7L, "secret123");
	}

	@Test
	@DisplayName("비로그인과 비밀번호 누락 요청을 거절한다")
	void rejectsMissingPasswordAndUnauthenticatedRequest() throws Exception {
		mvc.perform(delete("/api/v1/members/me")).andExpect(status().isUnauthorized());
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		for (String body : new String[] {"{}", "{\"password\":\"\"}"}) {
			mvc.perform(delete("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer access")
				.contentType("application/json").content(body)).andExpect(status().isBadRequest());
		}
		then(service).shouldHaveNoInteractions();
	}
}
