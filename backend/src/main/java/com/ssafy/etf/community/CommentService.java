package com.ssafy.etf.community;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;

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
