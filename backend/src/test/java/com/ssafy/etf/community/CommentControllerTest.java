package com.ssafy.etf.community;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(CommentController.class)
class CommentControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final OffsetDateTime CREATED_AT = OffsetDateTime.parse("2026-12-08T09:00:00+09:00");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LoginTokenService loginTokenService;

	@MockitoBean
	private CommentService commentService;

	@Test
	@DisplayName("비회원도 댓글 목록을 items로 감싸 페이지 정보 없이 받는다")
	void guestGetsCommentItems() throws Exception {
		given(commentService.getComments(1L, null)).willReturn(new CommentListResponse(List.of(
			new CommentItem(5L, "첫 댓글", "닉네임", "S-M-I", CREATED_AT, null, false),
			new CommentItem(6L, "탈퇴 회원 댓글", null, null, CREATED_AT, CREATED_AT, false))));

		mockMvc.perform(get("/api/v1/posts/1/comments"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].id").value(5))
			.andExpect(jsonPath("$.items[0].content").value("첫 댓글"))
			.andExpect(jsonPath("$.items[0].authorNickname").value("닉네임"))
			.andExpect(jsonPath("$.items[0].characterType").value("S-M-I"))
			.andExpect(jsonPath("$.items[0].createdAt").value("2026-12-08T09:00:00+09:00"))
			.andExpect(jsonPath("$.items[0].isOwner").value(false))
			.andExpect(jsonPath("$.items[1].authorNickname").doesNotExist())
			.andExpect(jsonPath("$.page").doesNotExist());
	}

	@Test
	@DisplayName("로그인한 회원이 조회하면 회원 ID로 본인 댓글을 가린다")
	void memberIdIsPassedForOwnership() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(commentService.getComments(1L, 42L)).willReturn(new CommentListResponse(List.of(
			new CommentItem(5L, "내 댓글", "나", null, CREATED_AT, null, true))));

		mockMvc.perform(get("/api/v1/posts/1/comments").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].isOwner").value(true));
	}

	@Test
	@DisplayName("없거나 삭제된 글의 댓글을 조회하면 404 POST_NOT_FOUND다")
	void missingPostReturns404() throws Exception {
		given(commentService.getComments(99L, null)).willThrow(new PostNotFoundException(99L));

		mockMvc.perform(get("/api/v1/posts/99/comments"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
	}

	@Test
	@DisplayName("댓글 목록에 만료·무효 토큰을 보내면 비회원으로 넘기지 않고 401 오류 코드를 준다")
	void rejectsSentTokenFailure() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.authenticate("revoked"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝난 묶음"));

		mockMvc.perform(get("/api/v1/posts/1/comments").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		mockMvc.perform(get("/api/v1/posts/1/comments").header(HttpHeaders.AUTHORIZATION, "Bearer revoked"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
		then(commentService).shouldHaveNoInteractions();
	}
}
