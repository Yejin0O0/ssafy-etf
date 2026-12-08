package com.ssafy.etf.community;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

public enum PostErrorCode implements ErrorCode {
	POST_NOT_FOUND(HttpStatus.NOT_FOUND);

	private final HttpStatus status;

	PostErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
