package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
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

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberErrorCode;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

	private static final long POST_ID = 7L;
	private static final Instant NOW = Instant.parse("2026-12-14T01:02:03.456789123Z");

	@Mock
	private CommentMapper commentMapper;
	@Mock
	private PostMapper postMapper;

	private CommentService commentService;

	@BeforeEach
	void setUp() {
		commentService = new CommentService(commentMapper, postMapper, Clock.fixed(NOW, ZoneOffset.UTC));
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
	@DisplayName("댓글 항목에 작성자 회원 ID가 담긴다 (MVP-C10)")
	void commentHasAuthorMemberId() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row(1L, 10L, "닉네임")));

		assertThat(commentService.getComments(POST_ID, null).items()).extracting(CommentItem::authorMemberId)
			.containsExactly(10L);
	}

	@Test
	@DisplayName("탈퇴한 회원의 댓글은 닉네임이 null이고 누구의 것도 아니다")
	void withdrawnAuthorCommentHasNoOwner() {
		given(postMapper.existsPost(POST_ID)).willReturn(true);
		given(commentMapper.findComments(POST_ID)).willReturn(List.of(row(1L, null, null)));

		assertThat(commentService.getComments(POST_ID, 10L).items()).singleElement().satisfies(item -> {
			assertThat(item.authorMemberId()).isNull();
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

	private void givenPostAndInsertAssignsId(long commentId) {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		willAnswer(invocation -> {
			invocation.<NewCommentRow>getArgument(0).setId(commentId);
			return null;
		}).given(commentMapper).insertComment(any());
		CommentRow saved = row(commentId, 42L, "나");
		given(commentMapper.findComment(commentId)).willReturn(Optional.of(saved));
	}

	@Test
	@DisplayName("회원이 댓글을 쓰면 글 행을 잠가 확인하고 정리한 본문과 UTC 작성 시각으로 저장해 본인 댓글로 돌려준다")
	void createCommentSavesAndReturnsOwnComment() {
		givenPostAndInsertAssignsId(9L);

		CommentItem created = commentService.createComment(POST_ID, 42L, new CommentCreateRequest("댓글"));

		ArgumentCaptor<NewCommentRow> saved = ArgumentCaptor.forClass(NewCommentRow.class);
		verify(commentMapper).insertComment(saved.capture());
		assertThat(saved.getValue().getPostId()).isEqualTo(POST_ID);
		assertThat(saved.getValue().getMemberId()).isEqualTo(42L);
		assertThat(saved.getValue().getContent()).isEqualTo("댓글");
		assertThat(saved.getValue().getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 14, 1, 2, 3, 456_789_000));
		assertThat(created.id()).isEqualTo(9L);
		assertThat(created.isOwner()).isTrue();
	}

	@Test
	@DisplayName("없거나 삭제된 글에 댓글을 쓰면 POST_NOT_FOUND로 거절하고 저장하지 않는다")
	void createCommentOnMissingPostIsNotFound() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> commentService.createComment(POST_ID, 42L, new CommentCreateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND));
		verify(commentMapper, never()).insertComment(any());
	}

	@Test
	@DisplayName("같은 회원이 같은 댓글을 연달아 두 번 써도 둘 다 저장한다 (작성 빈도 제한 없음)")
	void createCommentHasNoRateLimit() {
		givenPostAndInsertAssignsId(9L);

		commentService.createComment(POST_ID, 42L, new CommentCreateRequest("댓글"));
		commentService.createComment(POST_ID, 42L, new CommentCreateRequest("댓글"));

		verify(commentMapper, times(2)).insertComment(any());
	}

	@Test
	@DisplayName("쓰는 사이 작성자가 탈퇴해 저장이 막히면 500이 아니라 MEMBER_NOT_FOUND로 거절한다")
	void createCommentByWithdrawnMember() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		willThrow(new DataIntegrityViolationException("fk_comment_member")).given(commentMapper).insertComment(any());

		assertThatThrownBy(() -> commentService.createComment(POST_ID, 42L, new CommentCreateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
	}

	private CommentAuthorRow author(long commentId, Long memberId) {
		CommentAuthorRow row = new CommentAuthorRow();
		row.setId(commentId);
		row.setMemberId(memberId);
		return row;
	}

	@Test
	@DisplayName("작성자가 댓글을 고치면 글 행과 댓글을 잠가 확인하고 정리한 본문과 UTC 수정 시각으로 저장해 돌려준다")
	void updateCommentSavesAndReturnsEditedComment() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForUpdate(POST_ID, 9L)).willReturn(Optional.of(author(9L, 42L)));
		CommentRow edited = row(9L, 42L, "나");
		edited.setContent("고친 댓글");
		edited.setUpdatedAt(LocalDateTime.of(2026, 12, 14, 1, 2, 3, 456_789_000));
		given(commentMapper.findComment(9L)).willReturn(Optional.of(edited));

		CommentItem item = commentService.updateComment(POST_ID, 9L, 42L, new CommentUpdateRequest("고친 댓글"));

		verify(commentMapper).updateComment(9L, "고친 댓글", LocalDateTime.of(2026, 12, 14, 1, 2, 3, 456_789_000));
		assertThat(item.content()).isEqualTo("고친 댓글");
		assertThat(item.updatedAt()).isEqualTo(OffsetDateTime.parse("2026-12-14T10:02:03.456789+09:00"));
		assertThat(item.isOwner()).isTrue();
	}

	@Test
	@DisplayName("다른 회원이 댓글을 고치면 FORBIDDEN으로 거절하고 저장하지 않는다")
	void updateCommentByOtherMemberIsForbidden() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForUpdate(POST_ID, 9L)).willReturn(Optional.of(author(9L, 42L)));

		assertThatThrownBy(() -> commentService.updateComment(POST_ID, 9L, 43L, new CommentUpdateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		verify(commentMapper, never()).updateComment(any(Long.class), any(), any());
	}

	@Test
	@DisplayName("탈퇴한 회원의 댓글은 누구도 고칠 수 없어 FORBIDDEN이다")
	void updateWithdrawnAuthorCommentIsForbidden() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForUpdate(POST_ID, 9L)).willReturn(Optional.of(author(9L, null)));

		assertThatThrownBy(() -> commentService.updateComment(POST_ID, 9L, 42L, new CommentUpdateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		verify(commentMapper, never()).updateComment(any(Long.class), any(), any());
	}

	@Test
	@DisplayName("없거나 삭제된 글의 댓글을 고치면 댓글보다 먼저 POST_NOT_FOUND로 거절한다")
	void updateCommentOnMissingPostIsPostNotFound() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> commentService.updateComment(POST_ID, 9L, 42L, new CommentUpdateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND));
		then(commentMapper).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("그 글에 없거나 삭제된 댓글을 고치면 COMMENT_NOT_FOUND다")
	void updateMissingCommentIsCommentNotFound() {
		given(postMapper.lockPostForCommentWrite(POST_ID)).willReturn(Optional.of(POST_ID));
		given(commentMapper.lockCommentForUpdate(POST_ID, 9L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> commentService.updateComment(POST_ID, 9L, 42L, new CommentUpdateRequest("댓글")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND));
		verify(commentMapper, never()).updateComment(any(Long.class), any(), any());
	}
}
