package com.ssafy.etf.riskprofile;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 투자성향 테스트 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum RiskProfileErrorCode implements ErrorCode {
	/** 제출의 문항 버전이 지금 문항 버전과 다름 (MVP-T04 보충) */
	RISK_PROFILE_QUESTION_VERSION_CHANGED(HttpStatus.CONFLICT);

	private final HttpStatus status;

	RiskProfileErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
