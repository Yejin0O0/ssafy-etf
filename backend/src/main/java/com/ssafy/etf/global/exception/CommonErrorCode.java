package com.ssafy.etf.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 여러 도메인에서 쓰는 공통 오류 코드 (API 규약 7절 공통 오류 코드).
 */
public enum CommonErrorCode implements ErrorCode {
	INVALID_INPUT(HttpStatus.BAD_REQUEST),
	MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
	FORBIDDEN(HttpStatus.FORBIDDEN),
	RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
	EXTERNAL_SERVICE_ERROR(HttpStatus.BAD_GATEWAY),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

	private final HttpStatus status;

	CommonErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
