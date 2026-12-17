package com.ssafy.etf.community;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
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
			new CommentItem(5L, "첫 댓글", 3L, "닉네임", "S-M-I", CREATED_AT, null, false),
			new CommentItem(6L, "탈퇴 회원 댓글", null, null, null, CREATED_AT, CREATED_AT, false))));

		mockMvc.perform(get("/api/v1/posts/1/comments"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].id").value(5))
			.andExpect(jsonPath("$.items[0].content").value("첫 댓글"))
			.andExpect(jsonPath("$.items[0].authorMemberId").value(3))
			.andExpect(jsonPath("$.items[0].authorNickname").value("닉네임"))
			.andExpect(jsonPath("$.items[0].characterType").value("S-M-I"))
			.andExpect(jsonPath("$.items[0].createdAt").value("2026-12-08T09:00:00+09:00"))
			.andExpect(jsonPath("$.items[0].isOwner").value(false))
			.andExpect(jsonPath("$.items[1].authorMemberId").doesNotExist())
			.andExpect(jsonPath("$.items[1].authorNickname").doesNotExist())
			.andExpect(jsonPath("$.page").doesNotExist());
	}

	@Test
	@DisplayName("로그인한 회원이 조회하면 회원 ID로 본인 댓글을 가린다")
	void memberIdIsPassedForOwnership() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(commentService.getComments(1L, 42L)).willReturn(new CommentListResponse(List.of(
			new CommentItem(5L, "내 댓글", 42L, "나", null, CREATED_AT, null, true))));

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

	private void loginAsMember() {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
	}

	private org.springframework.test.web.servlet.ResultActions createComment(String json) throws Exception {
		return mockMvc.perform(post("/api/v1/posts/1/comments")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private static final CommentItem CREATED = new CommentItem(9L, "댓글", 42L, "나", null, CREATED_AT, null, true);

	@Test
	@DisplayName("토큰 없이 댓글을 쓰면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void createCommentRequiresLogin() throws Exception {
		mockMvc.perform(post("/api/v1/posts/1/comments")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"댓글\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(commentService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("회원이 댓글을 쓰면 201과 만든 댓글을 돌려준다")
	void createCommentReturnsCreatedComment() throws Exception {
		loginAsMember();
		given(commentService.createComment(eq(1L), eq(42L), any())).willReturn(CREATED);

		createComment("{\"content\":\"댓글\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(9))
			.andExpect(jsonPath("$.isOwner").value(true));
	}

	@Test
	@DisplayName("정리한 댓글을 넘긴다: CRLF·CR은 LF로, 앞뒤 White_Space는 지우고 가운데 줄바꿈은 둔다")
	void createCommentPassesNormalizedText() throws Exception {
		loginAsMember();
		given(commentService.createComment(eq(1L), eq(42L), any())).willReturn(CREATED);

		createComment("{\"content\":\"\\u00a0\\r\\n가\\r\\n\\r나 \\u3000\"}")
			.andExpect(status().isCreated());

		then(commentService).should().createComment(1L, 42L, new CommentCreateRequest("가\n\n나"));
	}

	@Test
	@DisplayName("빈 댓글과 공백만 있는 댓글은 400 INVALID_INPUT, REQUIRED로 거절한다")
	void createCommentRejectsBlank() throws Exception {
		loginAsMember();

		createComment("{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		createComment("{\"content\":\" \\r\\n\\u00a0\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		then(commentService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("가249+줄바꿈+나250(500자)은 통과하고, 나를 하나 더한 501자는 TOO_LONG으로 거절한다")
	void createCommentCountsCodePoints() throws Exception {
		loginAsMember();
		given(commentService.createComment(eq(1L), eq(42L), any())).willReturn(CREATED);
		String max = "가".repeat(249) + "\\r\\n" + "나".repeat(250);

		createComment("{\"content\":\"" + max + "\"}")
			.andExpect(status().isCreated());
		createComment("{\"content\":\"" + max + "나\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("TOO_LONG"));
	}

	@Test
	@DisplayName("이모지는 코드 포인트로 센다: 😀 500개는 통과하고 👨‍👩‍👧‍👦(7자) 72개(504자)는 거절한다")
	void createCommentCountsEmojiCodePoints() throws Exception {
		loginAsMember();
		given(commentService.createComment(eq(1L), eq(42L), any())).willReturn(CREATED);
		String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66";

		createComment("{\"content\":\"" + "\uD83D\uDE00".repeat(500) + "\"}")
			.andExpect(status().isCreated());
		createComment("{\"content\":\"" + family.repeat(72) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("TOO_LONG"));
	}

	@Test
	@DisplayName("삭제된 글에 댓글을 쓰면 404 POST_NOT_FOUND를 준다")
	void createCommentOnDeletedPostReturns404() throws Exception {
		loginAsMember();
		given(commentService.createComment(eq(1L), eq(42L), any())).willThrow(new PostNotFoundException(1L));

		createComment("{\"content\":\"댓글\"}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
	}

	@Test
	@DisplayName("작성자가 댓글을 삭제하면 본문 없이 204다")
	void deleteCommentReturnsNoContent() throws Exception {
		loginAs(MemberRole.USER);

		mockMvc.perform(delete("/api/v1/posts/1/comments/5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isNoContent())
			.andExpect(content().string(""));
		then(commentService).should().deleteComment(1L, 5L, 42L);
	}

	@Test
	@DisplayName("비회원이 댓글을 삭제하면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void deleteCommentRequiresLogin() throws Exception {
		mockMvc.perform(delete("/api/v1/posts/1/comments/5"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(commentService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("ADMIN도 역할로 통과하지 않고 남의 댓글이면 403 FORBIDDEN이다")
	void adminCannotDeleteOthersComment() throws Exception {
		loginAs(MemberRole.ADMIN);
		willThrow(new BusinessException(CommonErrorCode.FORBIDDEN, "작성자 아님"))
			.given(commentService).deleteComment(1L, 5L, 42L);

		mockMvc.perform(delete("/api/v1/posts/1/comments/5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("없거나 삭제된 글의 댓글을 삭제하면 404 POST_NOT_FOUND다")
	void deleteCommentOfMissingPostReturns404() throws Exception {
		loginAs(MemberRole.USER);
		willThrow(new PostNotFoundException(1L)).given(commentService).deleteComment(1L, 5L, 42L);

		mockMvc.perform(delete("/api/v1/posts/1/comments/5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
	}

	@Test
	@DisplayName("없거나 이미 삭제된 댓글을 삭제하면 404 COMMENT_NOT_FOUND다")
	void deleteMissingCommentReturns404() throws Exception {
		loginAs(MemberRole.USER);
		willThrow(new CommentNotFoundException(1L, 5L)).given(commentService).deleteComment(1L, 5L, 42L);

		mockMvc.perform(delete("/api/v1/posts/1/comments/5").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
	}

	private void loginAs(MemberRole role) {
		given(loginTokenService.authenticate(ACCESS)).willReturn(new AuthenticatedMember(42L, role, FAMILY_ID));
	}

	private static final CommentItem EDITED = new CommentItem(9L, "고친 댓글", 42L, "나", null, CREATED_AT, CREATED_AT,
		true);

	private org.springframework.test.web.servlet.ResultActions updateComment(String json) throws Exception {
		return mockMvc.perform(patch("/api/v1/posts/1/comments/9")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	@Test
	@DisplayName("토큰 없이 댓글을 고치면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void updateCommentRequiresLogin() throws Exception {
		mockMvc.perform(patch("/api/v1/posts/1/comments/9")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"content\":\"댓글\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(commentService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("작성자가 댓글을 고치면 200과 고친 본문·수정 시각을 돌려준다")
	void updateCommentReturnsEditedComment() throws Exception {
		loginAsMember();
		given(commentService.updateComment(eq(1L), eq(9L), eq(42L), any())).willReturn(EDITED);

		updateComment("{\"content\":\"고친 댓글\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content").value("고친 댓글"))
			.andExpect(jsonPath("$.updatedAt").value("2026-12-08T09:00:00+09:00"))
			.andExpect(jsonPath("$.isOwner").value(true));
	}

	@Test
	@DisplayName("고친 댓글도 작성과 같이 정리해 넘긴다: CRLF·CR은 LF로, 앞뒤 White_Space는 지우고 가운데 줄바꿈은 둔다")
	void updateCommentPassesNormalizedText() throws Exception {
		loginAsMember();
		given(commentService.updateComment(eq(1L), eq(9L), eq(42L), any())).willReturn(EDITED);

		updateComment("{\"content\":\"\\u00a0\\r\\n가\\r\\n\\r나 \\u3000\"}")
			.andExpect(status().isOk());

		then(commentService).should().updateComment(1L, 9L, 42L, new CommentUpdateRequest("가\n\n나"));
	}

	@Test
	@DisplayName("본문이 없거나 null이거나 공백만 있으면 400 INVALID_INPUT, REQUIRED로 거절한다")
	void updateCommentRejectsBlank() throws Exception {
		loginAsMember();

		updateComment("{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		updateComment("{\"content\":null}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		updateComment("{\"content\":\" \\r\\n\\u00a0\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		then(commentService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("고친 댓글도 코드 포인트로 센다: 500자·😀 500개는 통과하고 501자는 TOO_LONG으로 거절한다")
	void updateCommentCountsCodePoints() throws Exception {
		loginAsMember();
		given(commentService.updateComment(eq(1L), eq(9L), eq(42L), any())).willReturn(EDITED);
		String max = "가".repeat(249) + "\\r\\n" + "나".repeat(250);

		updateComment("{\"content\":\"" + max + "\"}")
			.andExpect(status().isOk());
		updateComment("{\"content\":\"" + "\uD83D\uDE00".repeat(500) + "\"}")
			.andExpect(status().isOk());
		updateComment("{\"content\":\"" + max + "나\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("TOO_LONG"));
	}

	@Test
	@DisplayName("남의 댓글이나 탈퇴한 회원의 댓글을 고치면 403 FORBIDDEN이다")
	void updateOthersCommentReturns403() throws Exception {
		loginAsMember();
		given(commentService.updateComment(eq(1L), eq(9L), eq(42L), any()))
			.willThrow(new BusinessException(CommonErrorCode.FORBIDDEN, "작성자 아님"));

		updateComment("{\"content\":\"댓글\"}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("삭제된 글의 댓글은 404 POST_NOT_FOUND, 없는 댓글은 404 COMMENT_NOT_FOUND다")
	void updateCommentNotFound() throws Exception {
		loginAsMember();
		given(commentService.updateComment(eq(1L), eq(9L), eq(42L), any()))
			.willThrow(new PostNotFoundException(1L))
			.willThrow(new CommentNotFoundException(1L, 9L));

		updateComment("{\"content\":\"댓글\"}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
		updateComment("{\"content\":\"댓글\"}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
	}
}
