package com.ssafy.etf.auth;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 인증 오류 코드 (API 규약 7절 인증 오류 코드, 인증 설계 05). 가입 코드는 그 기능을 만들 때 더한다.
 */
public enum AuthErrorCode implements ErrorCode {
	/** Access 토큰 만료. FE는 재발급 후 다시 요청한다 */
	AUTH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED),
	/** 서명·형식이 틀렸거나 회원·로그인 묶음이 유효하지 않은 Access 토큰 */
	AUTH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED),
	/** Refresh 토큰이 없거나, 만료됐거나, 끝난 묶음의 것 */
	AUTH_REFRESH_INVALID(HttpStatus.UNAUTHORIZED),
	/** 사용한 지 10초 안에 다시 온 Refresh(동시 요청) */
	AUTH_REFRESH_RETRY(HttpStatus.UNAUTHORIZED),
	/** 사용한 지 10초 이상 지나 다시 온 Refresh(탈취 의심). 그 묶음을 끝낸다 */
	AUTH_REFRESH_REUSED(HttpStatus.UNAUTHORIZED),
	/** 이메일 또는 비밀번호 불일치. 어느 쪽인지, 가입 여부는 드러내지 않는다 */
	AUTH_LOGIN_FAILED(HttpStatus.UNAUTHORIZED),
	/** 같은 이메일로 5번 연속 실패해 10분 동안 잠김. 가입하지 않은 이메일도 같다 */
	AUTH_LOGIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS);

	private final HttpStatus status;

	AuthErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
