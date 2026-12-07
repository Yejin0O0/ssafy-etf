package com.ssafy.etf.member;

/**
 * 이메일 계정을 만들 때 받는 값. 비밀번호 원문은 해시할 때만 쓰고, 문자열로 바꿀 때 가린다.
 */
public record NewLocalAccount(Email email, String rawPassword, String nickname, String termsVersion) {

	@Override
	public String toString() {
		return "NewLocalAccount[email=" + email.value() + ", rawPassword=****, nickname=" + nickname
			+ ", termsVersion=" + termsVersion + "]";
	}
}
