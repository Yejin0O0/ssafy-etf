package com.ssafy.etf.member;

/**
 * 탈퇴할 회원의 로그인 수단. 이메일 계정은 {@code email}·{@code passwordHash}가, 카카오 계정은 {@code kakaoUserId}가 있다.
 */
public record WithdrawalAccount(String email, String passwordHash, String kakaoUserId) {
	@Override
	public String toString() {
		return "WithdrawalAccount[redacted]";
	}
}
