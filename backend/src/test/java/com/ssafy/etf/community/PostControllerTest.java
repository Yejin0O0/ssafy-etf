package com.ssafy.etf.community;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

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
import com.ssafy.etf.global.exception.FieldErrorResponse;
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
			1L, "제목", "내용", 3L, "닉네임", null,
			OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
			null, false, 3, null, null, null);
		given(postService.getPostDetail(1L, null)).willReturn(item);

		mockMvc.perform(get("/api/v1/posts/1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(1))
			.andExpect(jsonPath("$.title").value("제목"))
			.andExpect(jsonPath("$.content").value("내용"))
			.andExpect(jsonPath("$.authorMemberId").value(3))
			.andExpect(jsonPath("$.authorNickname").value("닉네임"))
			.andExpect(jsonPath("$.commentCount").value(3))
			.andExpect(jsonPath("$.isOwner").value(false))
			.andExpect(jsonPath("$.authorFollowing").value(nullValue()));
	}

	@Test
	@DisplayName("로그인한 작성자가 조회하면 isOwner가 true이다")
	void ownerGetsIsOwnerTrue() throws Exception {
		PostDetailItem item = new PostDetailItem(
			1L, "제목", "내용", 3L, "닉네임", null,
			OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
			null, true, 0, null, null, null);
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(postService.getPostDetail(1L, 42L)).willReturn(item);

		mockMvc.perform(get("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isOwner").value(true));
	}

	@Test
	@DisplayName("다른 회원의 글을 보면 응답에 작성자 팔로우 여부 authorFollowing이 담긴다 (MVP-C18)")
	void memberGetsAuthorFollowing() throws Exception {
		PostDetailItem item = new PostDetailItem(
			1L, "제목", "내용", 3L, "닉네임", null,
			OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
			null, false, 0, null, null, true);
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
		given(postService.getPostDetail(1L, 42L)).willReturn(item);

		mockMvc.perform(get("/api/v1/posts/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.authorFollowing").value(true));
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

	private static final PostDetailItem CREATED = new PostDetailItem(
		7L, "제목", "본문", 3L, "닉네임", null,
		OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
		null, true, 0, null, null, null);

	private void loginAsMember() {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(42L, MemberRole.USER, FAMILY_ID));
	}

	private org.springframework.test.web.servlet.ResultActions createPost(String json) throws Exception {
		return mockMvc.perform(post("/api/v1/posts")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	@Test
	@DisplayName("토큰 없이 게시글을 등록하면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void createPostRequiresLogin() throws Exception {
		mockMvc.perform(post("/api/v1/posts")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"제목\",\"content\":\"본문\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("회원이 게시글을 등록하면 201과 만든 글을 돌려준다")
	void createPostReturnsCreatedPost() throws Exception {
		loginAsMember();
		given(postService.createPost(eq(42L), any())).willReturn(CREATED);

		createPost("{\"title\":\"제목\",\"content\":\"본문\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(7));
	}

	@Test
	@DisplayName("정리한 제목·본문을 서비스에 넘긴다: CRLF는 LF로, 앞뒤 White_Space는 지운다")
	void createPostPassesNormalizedText() throws Exception {
		loginAsMember();
		given(postService.createPost(eq(42L), any())).willReturn(CREATED);

		createPost("{\"title\":\"\\u00a0 제목 \\u0085\",\"content\":\"\\r\\n가\\r\\n나\\r \"}")
			.andExpect(status().isCreated());

		then(postService).should().createPost(42L, new PostCreateRequest("제목", "가\n나", null));
	}

	@Test
	@DisplayName("공백만 있는 제목·본문은 400 INVALID_INPUT, REQUIRED로 거절한다")
	void createPostRejectsBlankText() throws Exception {
		loginAsMember();

		createPost("{\"title\":\" \\u3000\",\"content\":\"\\r\\n\\u00a0\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'title')].code").value("REQUIRED"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("제목·본문이 없으면 400 INVALID_INPUT, REQUIRED로 거절한다")
	void createPostRejectsMissingText() throws Exception {
		loginAsMember();

		createPost("{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'title')].code").value("REQUIRED"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
	}

	@Test
	@DisplayName("제목 51자, 본문 2,001자는 코드 포인트로 세어 TOO_LONG으로 거절한다")
	void createPostRejectsTooLongText() throws Exception {
		loginAsMember();
		String title = "가".repeat(50) + "\uD83D\uDE00";
		String content = "가".repeat(2001);

		createPost("{\"title\":\"" + title + "\",\"content\":\"" + content + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'title')].code").value("TOO_LONG"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("TOO_LONG"));
	}

	@Test
	@DisplayName("제목 50자(가49+😀), 본문 2,000자(CRLF 포함)는 통과한다")
	void createPostAcceptsMaxLengthText() throws Exception {
		loginAsMember();
		given(postService.createPost(eq(42L), any())).willReturn(CREATED);
		String title = "가".repeat(49) + "\uD83D\uDE00";
		String content = "가".repeat(1000) + "\\r\\n" + "나".repeat(999);

		createPost("{\"title\":\"" + title + "\",\"content\":\"" + content + "\"}")
			.andExpect(status().isCreated());
	}

	@Test
	@DisplayName("고를 수 없는 ETF 태그면 400 INVALID_INPUT, etfTicker·ETF_NOT_SELECTABLE을 준다")
	void createPostRejectsUnselectableEtf() throws Exception {
		loginAsMember();
		given(postService.createPost(eq(42L), any())).willThrow(new BusinessException(
			CommonErrorCode.INVALID_INPUT, "고를 수 없는 ETF",
			Map.of(BusinessException.ERRORS,
				List.of(new FieldErrorResponse("etfTicker", "ETF_NOT_SELECTABLE", "고를 수 없는 ETF입니다.")))));

		createPost("{\"title\":\"제목\",\"content\":\"본문\",\"etfTicker\":\"000000\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[0].field").value("etfTicker"))
			.andExpect(jsonPath("$.errors[0].code").value("ETF_NOT_SELECTABLE"));
	}

	private static final PostDetailItem UPDATED = new PostDetailItem(
		7L, "새 제목", "새 본문", 3L, "닉네임", null,
		OffsetDateTime.parse("2026-01-01T09:00:00+09:00"),
		OffsetDateTime.parse("2026-01-02T09:00:00+09:00"), true, 0, null, null, null);

	private org.springframework.test.web.servlet.ResultActions updatePost(String json) throws Exception {
		return mockMvc.perform(patch("/api/v1/posts/7")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	@Test
	@DisplayName("수정 요청에 etfTicker가 없으면 400 MALFORMED_REQUEST이고 서비스를 부르지 않는다(생략으로 태그가 빠지지 않게)")
	void updatePostRequiresEtfTickerField() throws Exception {
		loginAsMember();
		updatePost("{\"title\":\"제목\",\"content\":\"본문\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("토큰 없이 게시글을 수정하면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void updatePostRequiresLogin() throws Exception {
		mockMvc.perform(patch("/api/v1/posts/7")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"title\":\"제목\",\"content\":\"본문\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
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
	@DisplayName("작성자가 수정하면 200과 수정된 글(updatedAt 포함)을 돌려준다")
	void updatePostReturnsUpdatedPost() throws Exception {
		loginAsMember();
		given(postService.updatePost(eq(7L), eq(42L), any())).willReturn(UPDATED);

		updatePost("{\"title\":\"새 제목\",\"content\":\"새 본문\",\"etfTicker\":null}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("새 제목"))
			.andExpect(jsonPath("$.updatedAt").value("2026-01-02T09:00:00+09:00"));
	}

	@Test
	@DisplayName("다른 회원의 글을 수정하면 403 FORBIDDEN을 준다")
	void updatePostByOtherMemberReturnsForbidden() throws Exception {
		loginAsMember();
		given(postService.updatePost(eq(7L), eq(42L), any()))
			.willThrow(new BusinessException(CommonErrorCode.FORBIDDEN, "작성자가 아님"));

		updatePost("{\"title\":\"제목\",\"content\":\"본문\",\"etfTicker\":null}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("없거나 삭제된 글을 수정하면 404 POST_NOT_FOUND를 준다")
	void updateMissingPostReturnsNotFound() throws Exception {
		loginAsMember();
		given(postService.updatePost(eq(7L), eq(42L), any())).willThrow(new PostNotFoundException(7L));

		updatePost("{\"title\":\"제목\",\"content\":\"본문\",\"etfTicker\":null}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
	}

	@Test
	@DisplayName("수정도 작성과 같이 정리한 제목·본문을 넘긴다: CRLF는 LF로, 앞뒤 White_Space는 지운다")
	void updatePostPassesNormalizedText() throws Exception {
		loginAsMember();
		given(postService.updatePost(eq(7L), eq(42L), any())).willReturn(UPDATED);

		updatePost("{\"title\":\"\\u00a0 제목 \\u0085\",\"content\":\"\\r\\n가\\r\\n나\\r \",\"etfTicker\":\"000001\"}")
			.andExpect(status().isOk());

		then(postService).should().updatePost(7L, 42L, new PostUpdateRequest("제목", "가\n나", "000001"));
	}

	@Test
	@DisplayName("수정에서 공백만 있는 제목·본문은 400 INVALID_INPUT, REQUIRED로 거절한다")
	void updatePostRejectsBlankText() throws Exception {
		loginAsMember();

		updatePost("{\"title\":\" \\u3000\",\"content\":\"\\r\\n\\u00a0\",\"etfTicker\":null}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'title')].code").value("REQUIRED"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("REQUIRED"));
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("수정에서 제목 가49+😀(50자)는 통과하고 가44+👨‍👩‍👧‍👦(51자)와 본문 2,001자는 TOO_LONG이다")
	void updatePostCountsCodePoints() throws Exception {
		loginAsMember();
		given(postService.updatePost(eq(7L), eq(42L), any())).willReturn(UPDATED);
		String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66";

		updatePost("{\"title\":\"" + "가".repeat(49) + "\uD83D\uDE00" + "\",\"content\":\"" + "가".repeat(2000)
			+ "\",\"etfTicker\":null}")
			.andExpect(status().isOk());
		updatePost("{\"title\":\"" + "가".repeat(44) + family + "\",\"content\":\"" + "가".repeat(2001)
			+ "\",\"etfTicker\":null}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[?(@.field == 'title')].code").value("TOO_LONG"))
			.andExpect(jsonPath("$.errors[?(@.field == 'content')].code").value("TOO_LONG"));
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
