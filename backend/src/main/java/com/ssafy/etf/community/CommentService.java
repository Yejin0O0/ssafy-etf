package com.ssafy.etf.community;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberErrorCode;

@Service
public class CommentService {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final CommentMapper commentMapper;
	private final PostMapper postMapper;
	private final Clock clock;

	public CommentService(CommentMapper commentMapper, PostMapper postMapper, Clock clock) {
		this.commentMapper = commentMapper;
		this.postMapper = postMapper;
		this.clock = clock;
	}

	/** 없거나 삭제된 글이면 POST_NOT_FOUND (MVP-C05~C09 공통). memberId는 비회원이면 null */
	public CommentListResponse getComments(long postId, Long memberId) {
		if (!postMapper.existsPost(postId)) {
			throw new PostNotFoundException(postId);
		}
		return new CommentListResponse(commentMapper.findComments(postId).stream()
			.map(row -> toItem(row, memberId))
			.toList());
	}

	/**
	 * 회원의 댓글을 저장하고 만든 댓글을 돌려준다 (MVP-C07). 본문은 요청에서 이미 정리·검증했다.
	 * 글 행을 FOR SHARE로 읽은 같은 트랜잭션에서 저장해, 글 삭제 뒤의 댓글은 항상 거절된다 (ERD 6절).
	 * 작성 빈도 제한과 중복 방지는 두지 않는다.
	 *
	 * @throws PostNotFoundException 없거나 삭제된 글
	 * @throws BusinessException 작성자가 그사이 탈퇴했으면 {@code MEMBER_NOT_FOUND}
	 */
	@Transactional
	public CommentItem createComment(long postId, long memberId, CommentCreateRequest request) {
		postMapper.lockPostForCommentWrite(postId).orElseThrow(() -> new PostNotFoundException(postId));
		NewCommentRow row = new NewCommentRow(postId, memberId, request.content(), nowUtc());
		try {
			commentMapper.insertComment(row);
		} catch (DataIntegrityViolationException ex) {
			// 토큰은 아직 유효한데 작성자가 그사이 탈퇴했다(fk_comment_member)
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "작성자 회원이 없습니다.", ex);
		}
		CommentRow saved = commentMapper.findComment(row.getId())
			.orElseThrow(() -> new IllegalStateException("방금 저장한 댓글이 없습니다. commentId=" + row.getId()));
		return toItem(saved, memberId);
	}

	/**
	 * 작성자 본인의 댓글을 소프트 삭제한다 (MVP-C09). 역할과 관계없이 본인인지만 본다.
	 *
	 * @throws PostNotFoundException 글이 없거나 삭제됨 (MVP-C05~C09 공통)
	 * @throws CommentNotFoundException 그 글에 삭제되지 않은 해당 댓글이 없음
	 * @throws BusinessException 작성자가 아니거나 작성자가 탈퇴한 댓글이면 {@code FORBIDDEN}
	 */
	@Transactional
	public void deleteComment(long postId, long commentId, long memberId) {
		postMapper.lockPostForCommentWrite(postId).orElseThrow(() -> new PostNotFoundException(postId));
		CommentAuthorRow comment = commentMapper.lockCommentForDelete(postId, commentId)
			.orElseThrow(() -> new CommentNotFoundException(postId, commentId));
		if (comment.getMemberId() == null || comment.getMemberId() != memberId) {
			throw new BusinessException(CommonErrorCode.FORBIDDEN,
				"작성자만 댓글을 삭제할 수 있습니다. commentId=" + commentId);
		}
		commentMapper.softDeleteComment(commentId);
	}

	/**
	 * 작성자 본인의 댓글 본문을 고치고 고친 댓글을 돌려준다 (MVP-C08). 본문은 요청에서 이미 정리·검증했다.
	 * 역할과 관계없이 본인인지만 보고, 작성자가 탈퇴한 댓글은 누구도 고칠 수 없다.
	 * 글 행을 FOR SHARE로 읽은 같은 트랜잭션에서 고쳐, 글 삭제 뒤의 수정은 항상 거절된다 (ERD 6절).
	 *
	 * @throws PostNotFoundException 글이 없거나 삭제됨 (MVP-C05~C09 공통). 댓글보다 먼저 본다
	 * @throws CommentNotFoundException 그 글에 삭제되지 않은 해당 댓글이 없음
	 * @throws BusinessException 작성자가 아니거나 작성자가 탈퇴한 댓글이면 {@code FORBIDDEN}
	 */
	@Transactional
	public CommentItem updateComment(long postId, long commentId, long memberId, CommentUpdateRequest request) {
		postMapper.lockPostForCommentWrite(postId).orElseThrow(() -> new PostNotFoundException(postId));
		CommentAuthorRow comment = commentMapper.lockCommentForUpdate(postId, commentId)
			.orElseThrow(() -> new CommentNotFoundException(postId, commentId));
		if (comment.getMemberId() == null || comment.getMemberId() != memberId) {
			throw new BusinessException(CommonErrorCode.FORBIDDEN,
				"작성자만 댓글을 수정할 수 있습니다. commentId=" + commentId);
		}
		commentMapper.updateComment(commentId, request.content(), nowUtc());
		CommentRow saved = commentMapper.findComment(commentId)
			.orElseThrow(() -> new IllegalStateException("방금 고친 댓글이 없습니다. commentId=" + commentId));
		return toItem(saved, memberId);
	}

	/** DB에는 UTC로 마이크로초까지 저장한다 (ERD) */
	private LocalDateTime nowUtc() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}

	private CommentItem toItem(CommentRow row, Long memberId) {
		boolean isOwner = memberId != null && memberId.equals(row.getMemberId());
		return new CommentItem(
			row.getId(),
			row.getContent(),
			row.getMemberId(),
			row.getAuthorNickname(),
			row.getCharacterType(),
			toKst(row.getCreatedAt()),
			row.getUpdatedAt() != null ? toKst(row.getUpdatedAt()) : null,
			isOwner);
	}

	private static OffsetDateTime toKst(LocalDateTime utc) {
		return utc.atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST);
	}
}
