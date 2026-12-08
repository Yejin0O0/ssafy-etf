package com.ssafy.etf.interestetf;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 관심 ETF 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum InterestEtfErrorCode implements ErrorCode {
	INTEREST_ETF_LIMIT_EXCEEDED(HttpStatus.CONFLICT);

	private final HttpStatus status;

	InterestEtfErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
