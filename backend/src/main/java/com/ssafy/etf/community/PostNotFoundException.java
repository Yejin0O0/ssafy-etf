package com.ssafy.etf.community;

import com.ssafy.etf.global.exception.BusinessException;

public class PostNotFoundException extends BusinessException {

	public PostNotFoundException(long postId) {
		super(PostErrorCode.POST_NOT_FOUND, "게시글을 찾을 수 없습니다. postId=" + postId);
	}
}
