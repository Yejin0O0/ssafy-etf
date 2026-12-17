package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.ssafy.etf.etf.EtfSelection;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberPageMapper;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-13T01:02:03.456789123Z");

	@Mock
	private PostMapper postMapper;

	@Mock
	private EtfSelection etfSelection;

	@Mock
	private MemberPageMapper memberPageMapper;

	private PostService postService;

	@BeforeEach
	void setUp() {
		postService = new PostService(postMapper, memberPageMapper, etfSelection, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	@DisplayName("조회 결과가 없으면 items가 비어 있고 hasNext가 false다")
	void emptyResult() {
		given(postMapper.findPosts(0, 10)).willReturn(List.of());
		given(postMapper.countPosts()).willReturn(0L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items()).isEmpty();
		assertThat(response.page().hasNext()).isFalse();
		assertThat(response.page().totalCount()).isEqualTo(0L);
	}

	@Test
	@DisplayName("게시글 항목에 제목·닉네임·캐릭터유형·작성일·댓글수가 포함된다")
	void requiredFields() {
		PostRow row = new PostRow();
		row.setId(1L);
		row.setTitle("게시글 제목");
		row.setMemberId(7L);
		row.setAuthorNickname("닉네임");
		row.setCharacterType("S-M-I");
		// DB에 UTC로 저장된 시각 (ERD 10줄). 10:00 UTC → 19:00 KST(+09:00)
		row.setCreatedAt(LocalDateTime.of(2026, 12, 7, 10, 0, 0));
		row.setCommentCount(3);
		given(postMapper.findPosts(0, 10)).willReturn(List.of(row));
		given(postMapper.countPosts()).willReturn(1L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items()).hasSize(1);
		PostSummaryItem item = response.items().get(0);
		assertThat(item.id()).isEqualTo(1L);
		assertThat(item.title()).isEqualTo("게시글 제목");
		assertThat(item.authorMemberId()).isEqualTo(7L);
		assertThat(item.authorNickname()).isEqualTo("닉네임");
		assertThat(item.characterType()).isEqualTo("S-M-I");
		assertThat(item.createdAt()).isEqualTo(OffsetDateTime.of(2026, 12, 7, 19, 0, 0, 0, ZoneOffset.ofHours(9)));
		assertThat(item.commentCount()).isEqualTo(3);
	}

	@Test
	@DisplayName("상장폐지 ETF 태그가 있는 글은 etfIsDelisted가 true다")
	void delistedEtf() {
		PostRow row = new PostRow();
		row.setId(1L);
		row.setTitle("제목");
		row.setCreatedAt(LocalDateTime.now());
		row.setEtfTicker("000000");
		row.setEtfIsDelisted(true);
		given(postMapper.findPosts(0, 10)).willReturn(List.of(row));
		given(postMapper.countPosts()).willReturn(1L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items().get(0).etfIsDelisted()).isTrue();
	}

	@Test
	@DisplayName("작성자가 탈퇴한 글은 로그인 회원이 봐도 isOwner가 false다 (MVP-C02, MVP-A06)")
	void withdrawnAuthorPostIsNotOwned() {
		PostDetailRow row = new PostDetailRow();
		row.setId(1L);
		row.setMemberId(null);
		row.setTitle("제목");
		row.setContent("본문");
		row.setCreatedAt(LocalDateTime.of(2026, 12, 13, 0, 0));
		given(postMapper.findPostById(1L)).willReturn(Optional.of(row));

		PostDetailItem item = postService.getPostDetail(1L, 42L);

		assertThat(item.isOwner()).isFalse();
		assertThat(item.authorMemberId()).isNull();
		assertThat(item.authorNickname()).isNull();
	}

	@Test
	@DisplayName("비회원이 글 상세를 보면 authorFollowing이 null이고 팔로우를 조회하지 않는다 (MVP-C18)")
	void guestGetsNullAuthorFollowing() {
		givenDetailOf(1L, 7L);

		PostDetailItem item = postService.getPostDetail(1L, null);

		assertThat(item.authorFollowing()).isNull();
		verify(memberPageMapper, never()).isFollowing(anyLong(), anyLong());
	}

	@Test
	@DisplayName("본인 글이면 authorFollowing이 null이고 팔로우를 조회하지 않는다 (MVP-C18)")
	void ownerGetsNullAuthorFollowing() {
		givenDetailOf(1L, 42L);

		PostDetailItem item = postService.getPostDetail(1L, 42L);

		assertThat(item.authorFollowing()).isNull();
		verify(memberPageMapper, never()).isFollowing(anyLong(), anyLong());
	}

	@Test
	@DisplayName("탈퇴한 작성자의 글이면 authorFollowing이 null이고 팔로우를 조회하지 않는다 (MVP-C18, MVP-A06)")
	void withdrawnAuthorGetsNullAuthorFollowing() {
		givenDetailOf(1L, null);

		PostDetailItem item = postService.getPostDetail(1L, 42L);

		assertThat(item.authorFollowing()).isNull();
		verify(memberPageMapper, never()).isFollowing(anyLong(), anyLong());
	}

	@Test
	@DisplayName("회원이 다른 회원의 글을 보면 authorFollowing이 그 작성자를 팔로우 중인지다 (MVP-C18)")
	void memberGetsAuthorFollowing() {
		givenDetailOf(1L, 7L);
		given(memberPageMapper.isFollowing(42L, 7L)).willReturn(true);
		givenDetailOf(2L, 8L);
		given(memberPageMapper.isFollowing(42L, 8L)).willReturn(false);

		assertThat(postService.getPostDetail(1L, 42L).authorFollowing()).isTrue();
		assertThat(postService.getPostDetail(2L, 42L).authorFollowing()).isFalse();
	}

	private void givenDetailOf(long postId, Long authorId) {
		PostDetailRow row = new PostDetailRow();
		row.setId(postId);
		row.setMemberId(authorId);
		row.setTitle("제목");
		row.setContent("본문");
		row.setCreatedAt(LocalDateTime.of(2026, 12, 13, 0, 0));
		given(postMapper.findPostById(postId)).willReturn(Optional.of(row));
	}

	@Test
	@DisplayName("요청한 size로 Mapper를 호출한다")
	void passesSizeToMapper() {
		given(postMapper.findPosts(0, 10)).willReturn(List.of());
		given(postMapper.countPosts()).willReturn(0L);

		postService.getPostList(0, 10);

		verify(postMapper).findPosts(0, 10);
	}

	@Test
	@DisplayName("팔로우한 회원이 없으면 팔로잉 탭 응답의 followingCount가 0이다")
	void followingPostsWithoutFollowings() {
		given(postMapper.findFollowingPosts(7L, 0, 10)).willReturn(List.of());
		given(postMapper.countFollowingPosts(7L)).willReturn(0L);
		given(postMapper.countFollowings(7L)).willReturn(0L);

		FollowingPostListResponse response = postService.getFollowingPosts(7L, 0, 10);

		assertThat(response.followingCount()).isZero();
		assertThat(response.items()).isEmpty();
		assertThat(response.page().totalCount()).isZero();
	}

	@Test
	@DisplayName("팔로우한 회원은 있지만 글이 없으면 followingCount는 0보다 크고 totalCount는 0이다")
	void followingPostsWithoutPosts() {
		given(postMapper.findFollowingPosts(7L, 0, 10)).willReturn(List.of());
		given(postMapper.countFollowingPosts(7L)).willReturn(0L);
		given(postMapper.countFollowings(7L)).willReturn(2L);

		FollowingPostListResponse response = postService.getFollowingPosts(7L, 0, 10);

		assertThat(response.followingCount()).isEqualTo(2);
		assertThat(response.page().totalCount()).isZero();
	}

	@Test
	@DisplayName("팔로잉 탭 글이 11개면 2페이지(page=1)는 hasNext가 false이고 1페이지는 true다")
	void followingPostsPageInfo() {
		given(postMapper.findFollowingPosts(7L, 0, 10)).willReturn(List.of());
		given(postMapper.findFollowingPosts(7L, 10, 10)).willReturn(List.of());
		given(postMapper.countFollowingPosts(7L)).willReturn(11L);
		given(postMapper.countFollowings(7L)).willReturn(1L);

		assertThat(postService.getFollowingPosts(7L, 0, 10).page().hasNext()).isTrue();
		assertThat(postService.getFollowingPosts(7L, 1, 10).page())
			.isEqualTo(new PageInfo(1, 10, false, 11L));
	}

	private void givenInsertAssignsId(long id) {
		willAnswer(invocation -> {
			invocation.<NewPostRow>getArgument(0).setId(id);
			return null;
		}).given(postMapper).insertPost(any());
		PostDetailRow row = new PostDetailRow();
		row.setId(id);
		row.setMemberId(42L);
		row.setTitle("제목");
		row.setContent("본문");
		row.setCreatedAt(LocalDateTime.of(2026, 12, 13, 0, 0));
		given(postMapper.findPostById(id)).willReturn(Optional.of(row));
	}

	@Test
	@DisplayName("태그 없이 등록하면 etf_ticker가 빈 글로 저장하고 만든 글을 작성자 본인 글로 돌려준다")
	void createPostWithoutTag() {
		givenInsertAssignsId(7L);

		PostDetailItem created = postService.createPost(42L, new PostCreateRequest("제목", "본문", null));

		ArgumentCaptor<NewPostRow> saved = ArgumentCaptor.forClass(NewPostRow.class);
		verify(postMapper).insertPost(saved.capture());
		assertThat(saved.getValue().getMemberId()).isEqualTo(42L);
		assertThat(saved.getValue().getTitle()).isEqualTo("제목");
		assertThat(saved.getValue().getContent()).isEqualTo("본문");
		assertThat(saved.getValue().getEtfTicker()).isNull();
		// DB에는 UTC로 마이크로초까지 저장한다 (ERD)
		assertThat(saved.getValue().getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 13, 1, 2, 3, 456_789_000));
		assertThat(created.id()).isEqualTo(7L);
		assertThat(created.isOwner()).isTrue();
		verify(etfSelection, never()).isSelectable(any());
	}

	@Test
	@DisplayName("상장 ETF 태그는 종목코드를 함께 저장한다")
	void createPostWithSelectableTag() {
		givenInsertAssignsId(7L);
		given(etfSelection.isSelectable("000001")).willReturn(true);

		postService.createPost(42L, new PostCreateRequest("제목", "본문", "000001"));

		ArgumentCaptor<NewPostRow> saved = ArgumentCaptor.forClass(NewPostRow.class);
		verify(postMapper).insertPost(saved.capture());
		assertThat(saved.getValue().getEtfTicker()).isEqualTo("000001");
	}

	@Test
	@DisplayName("고를 수 없는 ETF 태그(없는 코드·상장폐지)면 INVALID_INPUT, etfTicker·ETF_NOT_SELECTABLE로 거절하고 저장하지 않는다")
	void createPostRejectsUnselectableTag() {
		given(etfSelection.isSelectable("999999")).willReturn(false);

		assertThatThrownBy(() -> postService.createPost(42L, new PostCreateRequest("제목", "본문", "999999")))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
				assertThat(ex.getProperties().get(BusinessException.ERRORS)).asInstanceOf(
					org.assertj.core.api.InstanceOfAssertFactories.list(FieldErrorResponse.class))
					.extracting(FieldErrorResponse::field, FieldErrorResponse::code)
					.containsExactly(org.assertj.core.groups.Tuple.tuple("etfTicker", "ETF_NOT_SELECTABLE"));
			});
		verify(postMapper, never()).insertPost(any());
	}

	@Test
	@DisplayName("같은 회원이 연달아 두 번 등록해도 둘 다 저장한다 (작성 빈도 제한 없음)")
	void createPostHasNoRateLimit() {
		givenInsertAssignsId(7L);

		postService.createPost(42L, new PostCreateRequest("제목", "본문", null));
		postService.createPost(42L, new PostCreateRequest("제목", "본문", null));

		verify(postMapper, times(2)).insertPost(any());
	}

	@Test
	@DisplayName("등록 전에 작성자가 탈퇴해 저장이 막히면 500이 아니라 MEMBER_NOT_FOUND로 거절한다")
	void createPostByWithdrawnMember() {
		willThrow(new DataIntegrityViolationException("fk_post_member")).given(postMapper).insertPost(any());

		assertThatThrownBy(() -> postService.createPost(42L, new PostCreateRequest("제목", "본문", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
	}

	private void givenEditablePost(long postId, Long authorId, String etfTicker) {
		PostEditTarget target = new PostEditTarget();
		target.setId(postId);
		target.setMemberId(authorId);
		target.setEtfTicker(etfTicker);
		given(postMapper.lockPostForUpdate(postId)).willReturn(Optional.of(target));
		PostDetailRow row = new PostDetailRow();
		row.setId(postId);
		row.setMemberId(authorId);
		row.setTitle("새 제목");
		row.setContent("새 본문");
		row.setCreatedAt(LocalDateTime.of(2026, 12, 13, 0, 0));
		row.setUpdatedAt(LocalDateTime.of(2026, 12, 13, 1, 2, 3));
		lenient().when(postMapper.findPostById(postId)).thenReturn(Optional.of(row));
	}

	@Test
	@DisplayName("작성자 본인이 수정하면 정리된 제목·본문·태그와 수정 시각을 저장하고 수정된 글을 돌려준다")
	void updatePostByAuthor() {
		givenEditablePost(7L, 42L, null);
		given(etfSelection.isSelectable("000001")).willReturn(true);

		PostDetailItem updated = postService.updatePost(7L, 42L, new PostUpdateRequest("새 제목", "새 본문", "000001"));

		verify(postMapper).updatePost(7L, "새 제목", "새 본문", "000001",
			LocalDateTime.of(2026, 12, 13, 1, 2, 3, 456_789_000));
		assertThat(updated.id()).isEqualTo(7L);
		assertThat(updated.updatedAt()).isNotNull();
		assertThat(updated.isOwner()).isTrue();
	}

	@Test
	@DisplayName("다른 회원의 글을 수정하면 403 FORBIDDEN이고 저장하지 않는다")
	void updatePostByOtherMemberIsForbidden() {
		givenEditablePost(7L, 99L, null);

		assertThatThrownBy(() -> postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		verify(postMapper, never()).updatePost(anyLong(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("탈퇴한 회원의 글(작성자 없음)은 누구도 수정할 수 없어 403 FORBIDDEN이다")
	void updatePostOfWithdrawnMemberIsForbidden() {
		givenEditablePost(7L, null, null);

		assertThatThrownBy(() -> postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		verify(postMapper, never()).updatePost(anyLong(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("없거나 삭제된 글을 수정하면 남의 글이어도 404 POST_NOT_FOUND다")
	void updateMissingPostIsNotFound() {
		given(postMapper.lockPostForUpdate(7L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND));
	}

	@Test
	@DisplayName("기존 태그를 그대로 두면 상장폐지됐어도 상장 확인 없이 저장한다")
	void updatePostKeepsDelistedExistingTag() {
		givenEditablePost(7L, 42L, "000009");

		postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", "000009"));

		verify(etfSelection, never()).isSelectable(any());
		verify(postMapper).updatePost(eq(7L), any(), any(), eq("000009"), any());
	}

	@Test
	@DisplayName("태그를 빼면 etf_ticker를 비워 저장한다")
	void updatePostRemovesTag() {
		givenEditablePost(7L, 42L, "000009");

		postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", null));

		verify(postMapper).updatePost(eq(7L), any(), any(), isNull(), any());
	}

	@Test
	@DisplayName("다른 태그로 바꿀 때 새 태그가 고를 수 없는 ETF면 etfTicker·ETF_NOT_SELECTABLE로 거절하고 저장하지 않는다")
	void updatePostRejectsUnselectableNewTag() {
		givenEditablePost(7L, 42L, "000009");
		given(etfSelection.isSelectable("999999")).willReturn(false);

		assertThatThrownBy(() -> postService.updatePost(7L, 42L, new PostUpdateRequest("제목", "본문", "999999")))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
				assertThat(ex.getProperties().get(BusinessException.ERRORS)).asInstanceOf(
					org.assertj.core.api.InstanceOfAssertFactories.list(FieldErrorResponse.class))
					.extracting(FieldErrorResponse::field, FieldErrorResponse::code)
					.containsExactly(org.assertj.core.groups.Tuple.tuple("etfTicker", "ETF_NOT_SELECTABLE"));
			});
		verify(postMapper, never()).updatePost(anyLong(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("작성자 본인이 글을 삭제하면 소프트 삭제한다")
	void deletesOwnPost() {
		given(postMapper.lockPostForDelete(1L)).willReturn(Optional.of(author(1L, 42L)));

		postService.deletePost(1L, 42L);

		verify(postMapper).softDeletePost(1L);
	}

	@Test
	@DisplayName("다른 회원의 글을 삭제하면 FORBIDDEN이고 글을 지우지 않는다")
	void rejectsDeletingOthersPost() {
		given(postMapper.lockPostForDelete(1L)).willReturn(Optional.of(author(1L, 42L)));

		BusinessException failure = catchThrowableOfType(BusinessException.class, () -> postService.deletePost(1L, 7L));

		assertThat(failure.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
		verify(postMapper, never()).softDeletePost(anyLong());
	}

	@Test
	@DisplayName("작성자가 탈퇴한 글은 어느 회원이 삭제해도 FORBIDDEN이고 글이 남는다")
	void rejectsDeletingWithdrawnMembersPost() {
		given(postMapper.lockPostForDelete(1L)).willReturn(Optional.of(author(1L, null)));

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> postService.deletePost(1L, 42L));

		assertThat(failure.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
		verify(postMapper, never()).softDeletePost(anyLong());
	}

	@Test
	@DisplayName("없거나 이미 삭제된 글을 삭제하면 POST_NOT_FOUND다")
	void deletingMissingPostIsNotFound() {
		given(postMapper.lockPostForDelete(1L)).willReturn(Optional.empty());

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> postService.deletePost(1L, 42L));

		assertThat(failure.getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND);
		verify(postMapper, never()).softDeletePost(anyLong());
	}

	private static PostAuthorRow author(long postId, Long memberId) {
		PostAuthorRow row = new PostAuthorRow();
		row.setId(postId);
		row.setMemberId(memberId);
		return row;
	}
}
