package com.ssafy.etf.member;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.community.PostListResponse;
import com.ssafy.etf.community.PostService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(MemberPageController.class)
class MemberPageControllerTest {

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private MemberPageService memberPageService;
	@MockitoBean
	private PostService postService;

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
		given(postService.getMemberPosts(2L, 1, 10))
			.willReturn(new PostListResponse(List.of(), new PageInfo(1, 10, false, 0L)));
		mvc.perform(get("/api/v1/members/2/posts").param("page", "1"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.page.number").value(1))
			.andExpect(jsonPath("$.page.size").value(10));
		then(memberPageService).should().requireMember(2L);
	}

	@Test
	@DisplayName("없는 회원과 탈퇴 회원은 정보와 글 목록 모두 404다")
	void missingMember() throws Exception {
		given(memberPageService.getMember(99L, null))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		given(memberPageService.requireMember(99L))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
		for (String path : List.of("/api/v1/members/99", "/api/v1/members/99/posts")) {
			mvc.perform(get(path)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		}
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("음수 페이지와 과도한 크기를 거절한다")
	void invalidPage() throws Exception {
		mvc.perform(get("/api/v1/members/2/posts").param("page", "-1"))
			.andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/members/2/posts").param("size", "101"))
			.andExpect(status().isBadRequest());
	}
}
