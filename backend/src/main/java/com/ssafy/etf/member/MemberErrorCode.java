package com.ssafy.etf.member;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/** 회원 도메인 오류 코드 (API 규약 7절 '도메인 오류 코드'). */
public enum MemberErrorCode implements ErrorCode {
	MEMBER_EMAIL_DUPLICATED,
	MEMBER_NICKNAME_DUPLICATED;

	@Override
	public HttpStatus status() {
		return HttpStatus.CONFLICT;
	}
}
