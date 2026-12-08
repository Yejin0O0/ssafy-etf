package com.ssafy.etf.etf;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * ETF 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum EtfErrorCode implements ErrorCode {
	ETF_NOT_FOUND(HttpStatus.NOT_FOUND);

	private final HttpStatus status;

	EtfErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
