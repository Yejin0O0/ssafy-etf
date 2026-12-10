package com.ssafy.etf.member;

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

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 내 정보와 {@code members/me} 경로의 인증 (MVP-A05, API 규약 9절).
 */
@ApiSliceTest(MemberController.class)
class MemberControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private MemberService memberService;

	@Test
	@DisplayName("로그인 상태에서 내 정보는 회원 ID, 닉네임, 로그인 방식, 이메일, 팔로워·팔로잉 수를 준다")
	void returnsMyInfoOfEmailMember() throws Exception {
		givenLoggedIn(1L, MemberRole.USER);
		given(memberService.getMyInfo(1L)).willReturn(new MyInfo(1L, "투자자", LoginType.EMAIL, "user@example.com", 3, 2));

		mockMvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.memberId").value(1))
			.andExpect(jsonPath("$.nickname").value("투자자"))
			.andExpect(jsonPath("$.followerCount").value(3))
			.andExpect(jsonPath("$.followingCount").value(2))
			.andExpect(jsonPath("$.loginType").value("EMAIL"))
			.andExpect(jsonPath("$.email").value("user@example.com"));
	}

	@Test
	@DisplayName("카카오 계정은 로그인 방식 KAKAO이고 이메일은 null이다")
	void returnsNullEmailForKakaoMember() throws Exception {
		givenLoggedIn(2L, MemberRole.USER);
		given(memberService.getMyInfo(2L)).willReturn(new MyInfo(2L, "카카오회원", LoginType.KAKAO, null, 0, 0));

		mockMvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.loginType").value("KAKAO"))
			.andExpect(jsonPath("$.email").isEmpty());
	}

	@Test
	@DisplayName("토큰 없이 members/me와 그 하위 경로를 부르면 401 UNAUTHORIZED")
	void requiresLoginForMembersMe() throws Exception {
		expectProblem(mockMvc.perform(get("/api/v1/members/me")), 401, "UNAUTHORIZED");
		expectProblem(mockMvc.perform(get("/api/v1/members/me/interest-etfs")), 401, "UNAUTHORIZED");
		expectProblem(mockMvc.perform(delete("/api/v1/members/me")), 401, "UNAUTHORIZED");
		then(memberService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("만료된 Access는 AUTH_TOKEN_EXPIRED, 끝난 묶음의 Access는 AUTH_TOKEN_INVALID")
	void reportsTokenErrorCode() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.authenticate("revoked"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝난 묶음"));

		expectProblem(mockMvc.perform(get("/api/v1/members/me")
			.header(HttpHeaders.AUTHORIZATION, "Bearer expired")), 401, "AUTH_TOKEN_EXPIRED");
		expectProblem(mockMvc.perform(get("/api/v1/members/me")
			.header(HttpHeaders.AUTHORIZATION, "Bearer revoked")), 401, "AUTH_TOKEN_INVALID");
	}

	@Test
	@DisplayName("회원·묶음 상태를 확인하지 못하면 통과시키지 않고 500 INTERNAL_ERROR를 같은 오류 형식으로 준다")
	void rejectsWhenTokenStateCannotBeChecked() throws Exception {
		given(loginTokenService.authenticate(ACCESS)).willThrow(new IllegalStateException("db down"));

		expectProblem(mockMvc.perform(get("/api/v1/members/me")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)), 500, "INTERNAL_ERROR");
		then(memberService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("관리 API는 토큰이 없으면 401, USER면 403 FORBIDDEN")
	void restrictsAdminApiToAdmin() throws Exception {
		expectProblem(mockMvc.perform(post("/api/v1/admin/batch/run")), 401, "UNAUTHORIZED");

		givenLoggedIn(1L, MemberRole.USER);
		expectProblem(mockMvc.perform(post("/api/v1/admin/batch/run")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)), 403, "FORBIDDEN");
	}

	private void givenLoggedIn(long memberId, MemberRole role) {
		given(loginTokenService.authenticate(ACCESS)).willReturn(new AuthenticatedMember(memberId, role, FAMILY_ID));
	}

	private static void expectProblem(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.type").value("about:blank"))
			.andExpect(jsonPath("$.status").value(status))
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.errors").isArray());
	}
}
