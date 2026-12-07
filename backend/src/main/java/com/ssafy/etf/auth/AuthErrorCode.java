package com.ssafy.etf.auth;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 인증 오류 코드 (API 규약 7절 '인증 오류 코드', 인증 설계 05절).
 */
public enum AuthErrorCode implements ErrorCode {
	AUTH_TOKEN_EXPIRED,
	AUTH_TOKEN_INVALID,
	AUTH_REFRESH_INVALID,
	AUTH_REFRESH_RETRY,
	AUTH_REFRESH_REUSED;

	@Override
	public HttpStatus status() {
		return HttpStatus.UNAUTHORIZED;
	}
}
