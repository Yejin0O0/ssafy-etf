package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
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

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

	private static final long POST_ID = 7L;

	@Mock
	private CommentMapper commentMapper;
	@Mock
	private PostMapper postMapper;

	private CommentService commentService;

	@BeforeEach
	void setUp() {
		commentService = new CommentService(commentMapper, postMapper);
	}

	@Test
	@DisplayName("댓글 항목에 본문·닉네임·캐릭터 유형·KST 작성일·수정일이 담긴다")
	void commentItemFields() {
		CommentRow row = row(1L, 10L, "닉네임");
		row.setCharacterType("S-M-I");
		row.setUpdatedAt(LocalDateTime.of(2026, 12, 8, 1, 30));
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row));

		CommentListResponse response = commentService.getComments(POST_ID, null);

		assertThat(response.items()).singleElement().satisfies(item -> {
			assertThat(item.id()).isEqualTo(1L);
			assertThat(item.content()).isEqualTo("댓글 1");
			assertThat(item.authorNickname()).isEqualTo("닉네임");
			assertThat(item.characterType()).isEqualTo("S-M-I");
			// DB에 UTC로 저장된 시각 (ERD). 00:00 UTC → 09:00 KST
			assertThat(item.createdAt()).isEqualTo(OffsetDateTime.parse("2026-12-08T09:00:00+09:00"));
			assertThat(item.updatedAt()).isEqualTo(OffsetDateTime.parse("2026-12-08T10:30:00+09:00"));
		});
	}

	@Test
	@DisplayName("수정한 적 없는 댓글은 updatedAt이 null이다")
	void notEditedCommentHasNullUpdatedAt() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row(1L, 10L, "닉네임")));

		assertThat(commentService.getComments(POST_ID, null).items()).singleElement()
			.satisfies(item -> assertThat(item.updatedAt()).isNull());
	}

	@Test
	@DisplayName("작성자 본인의 댓글만 isOwner가 true다")
	void onlyOwnCommentIsOwner() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID))
			.willReturn(List.of(row(1L, 10L, "나"), row(2L, 20L, "남")));

		assertThat(commentService.getComments(POST_ID, 10L).items())
			.extracting(CommentItem::id, CommentItem::isOwner)
			.containsExactly(tuple(1L, true),
				tuple(2L, false));
	}

	@Test
	@DisplayName("비회원에게는 모든 댓글의 isOwner가 false다")
	void guestOwnsNothing() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row(1L, 10L, "닉네임")));

		assertThat(commentService.getComments(POST_ID, null).items()).extracting(CommentItem::isOwner)
			.containsExactly(false);
	}

	@Test
	@DisplayName("탈퇴한 회원의 댓글은 닉네임이 null이고 누구의 것도 아니다")
	void withdrawnAuthorCommentHasNoOwner() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row(1L, null, null)));

		assertThat(commentService.getComments(POST_ID, 10L).items()).singleElement().satisfies(item -> {
			assertThat(item.authorNickname()).isNull();
			assertThat(item.isOwner()).isFalse();
		});
	}

	@Test
	@DisplayName("댓글 순서는 Mapper가 준 순서(작성 시각·ID 오름차순)를 그대로 둔다")
	void keepsMapperOrder() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID))
			.willReturn(List.of(row(3L, 10L, "a"), row(1L, 10L, "a"), row(2L, 10L, "a")));

		assertThat(commentService.getComments(POST_ID, null).items()).extracting(CommentItem::id)
			.containsExactly(3L, 1L, 2L);
	}

	@Test
	@DisplayName("없거나 삭제된 글이면 POST_NOT_FOUND이고 댓글을 조회하지 않는다")
	void missingPostThrowsPostNotFound() {
		given(postMapper.existsPost(POST_ID)).willReturn(false);

		assertThatThrownBy(() -> commentService.getComments(POST_ID, null))
			.isInstanceOf(PostNotFoundException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(PostErrorCode.POST_NOT_FOUND);
		then(commentMapper).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("작성자 본인이 댓글을 삭제하면 소프트 삭제한다")
	void ownerSoftDeletesComment() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForDelete(POST_ID, 5L)).willReturn(Optional.of(commentAuthor(5L, 42L)));

		commentService.deleteComment(POST_ID, 5L, 42L);

		verify(commentMapper).softDeleteComment(5L);
	}

	@Test
	@DisplayName("다른 회원의 댓글을 삭제하면 FORBIDDEN이고 댓글을 지우지 않는다")
	void rejectsDeletingOthersComment() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForDelete(POST_ID, 5L)).willReturn(Optional.of(commentAuthor(5L, 42L)));

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> commentService.deleteComment(POST_ID, 5L, 7L));

		assertThat(failure.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
		verify(commentMapper, never()).softDeleteComment(anyLong());
	}

	@Test
	@DisplayName("작성자가 탈퇴한 댓글은 어느 회원이 삭제해도 FORBIDDEN이고 댓글이 남는다")
	void rejectsDeletingWithdrawnMembersComment() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForDelete(POST_ID, 5L)).willReturn(Optional.of(commentAuthor(5L, null)));

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> commentService.deleteComment(POST_ID, 5L, 42L));

		assertThat(failure.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
		verify(commentMapper, never()).softDeleteComment(anyLong());
	}

	@Test
	@DisplayName("없거나 삭제된 글의 댓글을 삭제하면 본인 댓글이어도 POST_NOT_FOUND이고 댓글을 보지 않는다")
	void deletingCommentOfMissingPostIsPostNotFound() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.empty());

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> commentService.deleteComment(POST_ID, 5L, 42L));

		assertThat(failure.getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND);
		then(commentMapper).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("없거나 이미 삭제됐거나 다른 글의 댓글을 삭제하면 COMMENT_NOT_FOUND다")
	void deletingMissingCommentIsCommentNotFound() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForDelete(POST_ID, 5L)).willReturn(Optional.empty());

		BusinessException failure = catchThrowableOfType(BusinessException.class,
			() -> commentService.deleteComment(POST_ID, 5L, 42L));

		assertThat(failure.getErrorCode()).isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND);
		verify(commentMapper, never()).softDeleteComment(anyLong());
	}

	private static CommentAuthorRow commentAuthor(long commentId, Long memberId) {
		CommentAuthorRow row = new CommentAuthorRow();
		row.setId(commentId);
		row.setMemberId(memberId);
		return row;
	}

	private CommentRow row(long id, Long memberId, String nickname) {
		CommentRow row = new CommentRow();
		row.setId(id);
		row.setMemberId(memberId);
		row.setContent("댓글 " + id);
		row.setAuthorNickname(nickname);
		row.setCreatedAt(LocalDateTime.of(2026, 12, 8, 0, 0));
		return row;
	}
}
