package com.ssafy.etf.auth;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 토큰을 받아들이지 않을 때 던진다. 응답은 401과 {@link AuthErrorCode}다.
 */
public class AuthException extends BusinessException {

	public AuthException(AuthErrorCode errorCode, String detail) {
		super(errorCode, detail);
	}

	@Override
	public AuthErrorCode getErrorCode() {
		return (AuthErrorCode)super.getErrorCode();
	}
}
