package com.ssafy.etf.auth;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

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
	@DisplayName("인증된 회원만 탈퇴시키고 Refresh 쿠키는 건드리지 않는다")
	void deletesOnlyAuthenticatedMemberWithoutTouchingRefreshCookie() throws Exception {
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		// Refresh 쿠키(Path=/api/v1/auth)는 이 요청에 실리지 않아 누구의 쿠키인지 알 수 없다.
		// 그사이 다른 탭이 다른 계정으로 로그인했을 수 있으므로 만료시키지 않는다 (#132).
		// 탈퇴한 회원의 Refresh는 서버에서 지워져 재발급이 거부된다
		mvc.perform(delete("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer access")
			.contentType("application/json").content("{\"password\":\"secret123\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		then(service).should().withdraw(7L, "secret123");
	}

	@Test
	@DisplayName("비로그인과 비밀번호 누락·공백 요청을 INVALID_INPUT으로 거절한다")
	void rejectsMissingPasswordAndUnauthenticatedRequest() throws Exception {
		mvc.perform(delete("/api/v1/members/me")).andExpect(status().isUnauthorized());
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		for (String body : new String[] {"{}", "{\"password\":\"\"}", "{\"password\":\"   \"}"}) {
			withdraw(body).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.errors[0].field").value("password"));
		}
		then(service).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("가입 규칙의 최대 길이인 64코드 포인트 비밀번호는 UTF-16 길이가 65여도 탈퇴 서비스로 넘긴다")
	void acceptsPasswordUpToSixtyFourCodePoints() throws Exception {
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		String ascii = "a1" + "b".repeat(62);
		String emoji = "a1" + "b".repeat(61) + "\uD83D\uDE00";
		for (String password : new String[] {ascii, emoji}) {
			withdraw("{\"password\":\"" + password + "\"}").andExpect(status().isNoContent());
			then(service).should().withdraw(7L, password);
		}
	}

	@Test
	@DisplayName("65코드 포인트 비밀번호는 탈퇴 서비스를 부르지 않고 INVALID_INPUT·TOO_LONG으로 거절한다")
	void rejectsPasswordOverSixtyFourCodePoints() throws Exception {
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		String ascii = "a1" + "b".repeat(63);
		String emoji = "a1" + "b".repeat(62) + "\uD83D\uDE00";
		for (String password : new String[] {ascii, emoji}) {
			withdraw("{\"password\":\"" + password + "\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.errors[0].field").value("password"))
				.andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
		}
		then(service).shouldHaveNoInteractions();
	}

	private ResultActions withdraw(String body) throws Exception {
		return mvc.perform(delete("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer access")
			.contentType("application/json").content(body));
	}
}
