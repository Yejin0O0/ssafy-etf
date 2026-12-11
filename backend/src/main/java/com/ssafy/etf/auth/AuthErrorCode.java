package com.ssafy.etf.auth;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 인증 오류 코드 (API 규약 7절 인증·도메인 오류 코드, 인증 설계 05).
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
	AUTH_LOGIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS),
	/** 이메일 인증 코드가 틀림. 본문 {@code remainingAttempts}에 남은 횟수를 담는다 */
	AUTH_VERIFICATION_CODE_MISMATCH(HttpStatus.BAD_REQUEST),
	/** 이메일 인증 코드가 만료됐거나, 5번 틀렸거나, 새 코드로 바뀌었거나, 이미 확인함 */
	AUTH_VERIFICATION_CODE_EXPIRED(HttpStatus.GONE),
	/** 인증 증표가 없거나, 만료됐거나, 이미 썼거나, 새 코드 발송으로 무효. 이유를 구분하지 않는다 */
	AUTH_VERIFICATION_PROOF_EXPIRED(HttpStatus.GONE),
	/** 비밀번호 재설정 링크가 없거나, 30분이 지났거나, 이미 썼거나, 새 요청으로 무효. 이유를 구분하지 않는다 */
	AUTH_PASSWORD_RESET_EXPIRED(HttpStatus.GONE),
	/** 카카오 가입용 쿠키가 없거나 만료됨. 카카오 로그인부터 다시 한다 */
	AUTH_KAKAO_SIGNUP_EXPIRED(HttpStatus.GONE),
	/** 카카오 로그인 실패. 콜백에서는 로그인 화면 주소의 쿼리로, 로그인 마무리 요청에서는 본문으로 알린다 */
	AUTH_OAUTH_FAILED(HttpStatus.UNAUTHORIZED);

	private final HttpStatus status;

	AuthErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
