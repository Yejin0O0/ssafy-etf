package com.ssafy.etf.updates;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * ETF 소식 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum UpdateErrorCode implements ErrorCode {
	/** 소식이 없거나 숨김, 또는 아직 화면에 보일 상태가 아님(해설 대기·수집만 함). 이유를 구분하지 않는다(UPD-05) */
	UPDATE_NOT_FOUND(HttpStatus.NOT_FOUND);

	private final HttpStatus status;

	UpdateErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
