package com.ssafy.etf.member;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 회원 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum MemberErrorCode implements ErrorCode {
	MEMBER_EMAIL_DUPLICATED(HttpStatus.CONFLICT),
	MEMBER_NICKNAME_DUPLICATED(HttpStatus.CONFLICT),
	MEMBER_KAKAO_ACCOUNT_DUPLICATED(HttpStatus.CONFLICT),
	MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND),
	FOLLOW_SELF_NOT_ALLOWED(HttpStatus.BAD_REQUEST);

	private final HttpStatus status;

	MemberErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
