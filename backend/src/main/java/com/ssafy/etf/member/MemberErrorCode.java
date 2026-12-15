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
	FOLLOW_SELF_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
	/** 탈퇴 확인 비밀번호가 맞지 않음. 데이터와 로그인 상태는 그대로다 (MVP-A06) */
	MEMBER_WITHDRAWAL_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST),
	/** 로그인·탈퇴 확인을 합쳐 5번 연속 틀려 10분 동안 탈퇴 확인이 잠김. 맞는 비밀번호도 거절한다 (MVP-A06) */
	MEMBER_WITHDRAWAL_LOCKED(HttpStatus.TOO_MANY_REQUESTS);

	private final HttpStatus status;

	MemberErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
