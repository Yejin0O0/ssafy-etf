package com.ssafy.etf.community;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

public enum CommentErrorCode implements ErrorCode {
	COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND);

	private final HttpStatus status;

	CommentErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
