package com.ssafy.etf.community;

import com.ssafy.etf.global.exception.BusinessException;

public class CommentNotFoundException extends BusinessException {

	public CommentNotFoundException(long postId, long commentId) {
		super(CommentErrorCode.COMMENT_NOT_FOUND,
			"댓글을 찾을 수 없습니다. postId=" + postId + ", commentId=" + commentId);
	}
}
