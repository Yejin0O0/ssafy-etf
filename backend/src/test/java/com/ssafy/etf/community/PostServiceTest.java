package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.pagination.PageInfo;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

	@Mock
	private PostMapper postMapper;

	private PostService postService;

	@BeforeEach
	void setUp() {
		postService = new PostService(postMapper);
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
