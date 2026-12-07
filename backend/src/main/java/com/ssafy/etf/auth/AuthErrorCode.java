package com.ssafy.etf.auth;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 인증 오류 코드 (API 규약 7절 인증 오류 코드, 인증 설계 05). 로그인·가입 코드는 그 기능을 만들 때 더한다.
 */
public enum AuthErrorCode implements ErrorCode {
	/** Access 토큰 만료. FE는 재발급 후 다시 요청한다 */
	AUTH_TOKEN_EXPIRED,
	/** 서명·형식이 틀렸거나 회원·로그인 묶음이 유효하지 않은 Access 토큰 */
	AUTH_TOKEN_INVALID,
	/** Refresh 토큰이 없거나, 만료됐거나, 끝난 묶음의 것 */
	AUTH_REFRESH_INVALID,
	/** 사용한 지 10초 안에 다시 온 Refresh(동시 요청) */
	AUTH_REFRESH_RETRY,
	/** 사용한 지 10초 이상 지나 다시 온 Refresh(탈취 의심). 그 묶음을 끝낸다 */
	AUTH_REFRESH_REUSED;

	@Override
	public HttpStatus status() {
		return HttpStatus.UNAUTHORIZED;
	}
}
