package com.ssafy.etf.community;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(PostController.class)
class PostControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LoginTokenService loginTokenService;

	@MockitoBean
	private PostService postService;

	@Test
	@DisplayName("인증 없이 게시글 목록을 조회할 수 있다")
	void getPostListWithoutAuth() throws Exception {
		given(postService.getPostList(0, 20)).willReturn(
			new PostListResponse(List.of(), new PageInfo(0, 20, false, 0L)));

		mockMvc.perform(get("/api/v1/posts"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("page가 음수이면 400 INVALID_INPUT을 반환한다")
	void negativePageReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/posts").param("page", "-1"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("page가 문자열이면 400 MALFORMED_REQUEST를 반환한다")
	void nonNumericPageReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/posts").param("page", "abc"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	@Test
	@DisplayName("size가 100을 초과하면 400 INVALID_INPUT을 반환한다")
	void oversizedRequestReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/posts").param("size", "101"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("인증 없이 게시글 상세를 조회할 수 있다")
	void getPostDetailWithoutAuth() throws Exception {
		PostDetailItem item = new PostDetailItem(
			1L, "제목", "내용", "닉네임", null,
			OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
			null, false, 3, null, null);
		given(postService.getPostDetail(1L, null)).willReturn(item);

		mockMvc.perform(get("/api/v1/posts/1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(1))
			.andExpect(jsonPath("$.title").value("제목"))
			.andExpect(jsonPath("$.content").value("내용"))
			.andExpect(jsonPath("$.authorNickname").value("닉네임"))
			.andExpect(jsonPath("$.commentCount").value(3))
			.andExpect(jsonPath("$.isOwner").value(false));
	}

	@Test
	@DisplayName("로그인한 작성자가 조회하면 isOwner가 true이다")
	void ownerGetsIsOwnerTrue() throws Exception {
		PostDetailItem item = new PostDetailItem(
			1L, "제목", "내용", "닉네임", null,
			OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
			null, true, 0, null, null);
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(postService.getPostDetail(1L, 42L)).willReturn(item);

		mockMvc.perform(get("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isOwner").value(true));
	}

	@Test
	@DisplayName("게시글 상세에 만료·무효 토큰을 보내면 비회원으로 넘기지 않고 401 오류 코드를 준다")
	void postDetailRejectsSentTokenFailure() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.authenticate("revoked"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝난 묶음"));

		mockMvc.perform(get("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		mockMvc.perform(get("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer revoked"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_INVALID"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("게시글 목록은 만료된 토큰이 와도 공개로 조회한다")
	void postListStaysPublicWithExpiredToken() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(postService.getPostList(0, 20)).willReturn(
			new PostListResponse(List.of(), new PageInfo(0, 20, false, 0L)));

		mockMvc.perform(get("/api/v1/posts").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("없는 게시글을 조회하면 404 POST_NOT_FOUND를 반환한다")
	void notFoundPostReturns404() throws Exception {
		given(postService.getPostDetail(99L, null)).willThrow(new PostNotFoundException(99L));

		mockMvc.perform(get("/api/v1/posts/99"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
	}

	@Test
	@DisplayName("토큰 없이 팔로잉 탭 글 목록을 조회하면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void followingPostsRequireLogin() throws Exception {
		mockMvc.perform(get("/api/v1/posts/following"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("로그인한 회원은 팔로잉 탭 글 목록과 followingCount를 받는다")
	void followingPostsForMember() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(postService.getFollowingPosts(42L, 1, 10)).willReturn(
			new FollowingPostListResponse(List.of(), new PageInfo(1, 10, false, 11L), 3L));

		mockMvc.perform(get("/api/v1/posts/following").param("page", "1").param("size", "10")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.followingCount").value(3))
			.andExpect(jsonPath("$.page.totalCount").value(11))
			.andExpect(jsonPath("$.items").isArray());
	}

	@Test
	@DisplayName("토큰 없이 팔로잉 탭 글 목록에 HEAD를 보내도 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void followingPostsHeadRequiresLogin() throws Exception {
		mockMvc.perform(head("/api/v1/posts/following"))
			.andExpect(status().isUnauthorized());
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("토큰 없이 게시글을 삭제하면 401 UNAUTHORIZED이고 삭제하지 않는다")
	void deletePostRequiresLogin() throws Exception {
		mockMvc.perform(delete("/api/v1/posts/1"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("로그인한 회원이 게시글을 삭제하면 회원 ID로 삭제하고 본문 없는 204를 준다")
	void deletePostReturnsNoContent() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));

		mockMvc.perform(delete("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isNoContent())
			.andExpect(content().string(""));
		then(postService).should().deletePost(1L, 42L);
	}

	@Test
	@DisplayName("ADMIN도 역할로 통과하지 않고 같은 본인 확인을 거쳐 남의 글이면 403 FORBIDDEN이다")
	void adminCannotDeleteOthersPost() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, FAMILY_ID));
		willThrow(new BusinessException(CommonErrorCode.FORBIDDEN, "작성자 아님"))
			.given(postService).deletePost(9L, 1L);

		mockMvc.perform(delete("/api/v1/posts/9").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}
}
