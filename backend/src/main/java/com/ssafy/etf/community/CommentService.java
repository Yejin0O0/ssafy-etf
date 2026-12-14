package com.ssafy.etf.community;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

@Service
public class CommentService {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final CommentMapper commentMapper;
	private final PostMapper postMapper;

	public CommentService(CommentMapper commentMapper, PostMapper postMapper) {
		this.commentMapper = commentMapper;
		this.postMapper = postMapper;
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

	private CommentItem toItem(CommentRow row, Long memberId) {
		boolean isOwner = memberId != null && memberId.equals(row.getMemberId());
		return new CommentItem(
			row.getId(),
			row.getContent(),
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
