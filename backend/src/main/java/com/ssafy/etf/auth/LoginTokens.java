package com.ssafy.etf.auth;

/**
 * 로그인·재발급으로 내려주는 로그인 토큰. Access는 응답 본문, Refresh는 쿠키로 보낸다.
 *
 * @param accessToken Access 토큰(30분)
 * @param refreshToken Refresh 토큰 원문. DB에는 해시만 있다
 */
public record LoginTokens(String accessToken, String refreshToken) {

	@Override
	public String toString() {
		return "LoginTokens[***]";
	}
}
