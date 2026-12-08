package com.ssafy.etf.member;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.community.PostListResponse;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(MemberPageController.class)
class MemberPageControllerTest {

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private MemberPageService memberPageService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("비회원도 공개 정보를 조회하고 이메일과 로그인 방식은 응답에 없다")
	void publicMemberResponse() throws Exception {
		given(memberPageService.getMember(2L, null))
			.willReturn(new MemberPageResponse(2L, "테스트회원", null, 3, 4, null));
		mvc.perform(get("/api/v1/members/2"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.nickname").value("테스트회원"))
			.andExpect(jsonPath("$.followerCount").value(3))
			.andExpect(jsonPath("$.followingCount").value(4))
			.andExpect(jsonPath("$.email").doesNotExist())
			.andExpect(jsonPath("$.loginType").doesNotExist());
	}

	@Test
	@DisplayName("회원 글 목록은 공개이고 기본 크기는 10이다")
	void publicMemberPosts() throws Exception {
		given(memberPageService.getMemberPosts(2L, 1, 10))
			.willReturn(new PostListResponse(List.of(), new PageInfo(1, 10, false, 0L)));
		mvc.perform(get("/api/v1/members/2/posts").param("page", "1"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.page.number").value(1))
			.andExpect(jsonPath("$.page.size").value(10));
	}

	@Test
	@DisplayName("없는 회원과 탈퇴 회원은 정보와 글 목록 모두 404다")
	void missingMember() throws Exception {
		given(memberPageService.getMember(99L, null))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		given(memberPageService.getMemberPosts(99L, 0, 10))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		for (String path : List.of("/api/v1/members/99", "/api/v1/members/99/posts")) {
			mvc.perform(get(path)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		}
	}

	@Test
	@DisplayName("음수 페이지와 과도한 크기를 거절한다")
	void invalidPage() throws Exception {
		mvc.perform(get("/api/v1/members/2/posts").param("page", "-1"))
			.andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/members/2/posts").param("size", "101"))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("회원 조회에 만료·무효 토큰을 보내면 비회원으로 넘기지 않고 401 오류 코드를 준다")
	void rejectsSentTokenFailure() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.authenticate("revoked"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝난 묶음"));
		mvc.perform(get("/api/v1/members/2").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		mvc.perform(get("/api/v1/members/2").header(HttpHeaders.AUTHORIZATION, "Bearer revoked"))
			.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
		then(memberPageService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("회원의 글 목록은 만료된 토큰이 와도 공개로 조회한다")
	void memberPostsStayPublic() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(memberPageService.getMemberPosts(2L, 0, 10))
			.willReturn(new PostListResponse(List.of(), new PageInfo(0, 10, false, 0L)));
		mvc.perform(get("/api/v1/members/2/posts").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("비회원도 팔로워·팔로잉 목록을 조회하고 기본 크기는 20이다")
	void publicFollowLists() throws Exception {
		given(memberPageService.getFollowers(2L, 0, 20)).willReturn(new FollowMemberListResponse(
			List.of(new FollowMemberItem(5L, "테스트회원", null)), new PageInfo(0, 20, false, 1L)));
		given(memberPageService.getFollowings(2L, 1, 20))
			.willReturn(new FollowMemberListResponse(List.of(), new PageInfo(1, 20, false, 0L)));
		mvc.perform(get("/api/v1/members/2/followers"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].memberId").value(5))
			.andExpect(jsonPath("$.items[0].nickname").value("테스트회원"))
			.andExpect(jsonPath("$.page.size").value(20))
			.andExpect(jsonPath("$.page.totalCount").value(1));
		mvc.perform(get("/api/v1/members/2/following").param("page", "1"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.page.number").value(1));
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원의 팔로워·팔로잉 목록은 404이고 잘못된 페이지는 400이다")
	void followListErrors() throws Exception {
		given(memberPageService.getFollowers(99L, 0, 20))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		given(memberPageService.getFollowings(99L, 0, 20))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		for (String path : List.of("/api/v1/members/99/followers", "/api/v1/members/99/following")) {
			mvc.perform(get(path)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
			mvc.perform(get(path).param("page", "-1")).andExpect(status().isBadRequest());
			mvc.perform(get(path).param("size", "101")).andExpect(status().isBadRequest());
		}
	}
}
