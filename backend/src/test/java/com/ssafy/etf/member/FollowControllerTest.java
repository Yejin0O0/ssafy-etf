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

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 팔로우·언팔로우 API의 응답과 인증 (MVP-C18, API 규약 9절).
 */
@ApiSliceTest(FollowController.class)
class FollowControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final String URL = "/api/v1/members/{memberId}/follow";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private FollowService followService;

	@Test
	@DisplayName("팔로우하면 200과 팔로우 상태, 대상의 팔로워 수를 준다")
	void follows() throws Exception {
		givenLoggedIn(1L);
		given(followService.follow(1L, 2L)).willReturn(new FollowStatus(true, 3));

		mockMvc.perform(put(URL, 2L).header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.following").value(true))
			.andExpect(jsonPath("$.followerCount").value(3));
	}

	@Test
	@DisplayName("언팔로우는 204가 아니라 본문 있는 200으로 팔로우 상태와 팔로워 수를 준다")
	void unfollows() throws Exception {
		givenLoggedIn(1L);
		given(followService.unfollow(1L, 2L)).willReturn(new FollowStatus(false, 0));

		mockMvc.perform(delete(URL, 2L).header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.following").value(false))
			.andExpect(jsonPath("$.followerCount").value(0));
	}

	@Test
	@DisplayName("토큰 없이 팔로우·언팔로우하면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void requiresLogin() throws Exception {
		expectProblem(mockMvc.perform(put(URL, 2L)), 401, "UNAUTHORIZED");
		expectProblem(mockMvc.perform(delete(URL, 2L)), 401, "UNAUTHORIZED");
		then(followService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("자기 자신을 팔로우하면 400 FOLLOW_SELF_NOT_ALLOWED")
	void rejectsSelfFollow() throws Exception {
		givenLoggedIn(1L);
		given(followService.follow(1L, 1L))
			.willThrow(new BusinessException(MemberErrorCode.FOLLOW_SELF_NOT_ALLOWED, "자기 자신"));

		expectProblem(mockMvc.perform(put(URL, 1L).header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)), 400,
			"FOLLOW_SELF_NOT_ALLOWED");
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원을 팔로우하면 404 MEMBER_NOT_FOUND")
	void rejectsMissingMember() throws Exception {
		givenLoggedIn(1L);
		given(followService.follow(1L, 99L))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "없는 회원"));

		expectProblem(mockMvc.perform(put(URL, 99L).header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)), 404,
			"MEMBER_NOT_FOUND");
	}

	private void givenLoggedIn(long memberId) {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(memberId, MemberRole.USER, FAMILY_ID));
	}

	private static void expectProblem(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.errors").isArray());
	}
}
