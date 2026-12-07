package com.ssafy.etf.member;

/**
 * 이메일 계정 가입에 필요한 값. 이메일 인증과 비밀번호 규칙 확인은 가입 기능(MVP-A01)이 먼저 한다.
 *
 * @param email 입력한 이메일. 저장할 때 정규화한다
 * @param password 비밀번호 원문. 해시만 저장한다
 * @param nickname 닉네임
 * @param termsVersion 동의한 약관 버전
 */
public record NewEmailMember(String email, String password, String nickname, String termsVersion) {

	@Override
	public String toString() {
		// 비밀번호 원문이 로그에 찍히지 않게 한다
		return "NewEmailMember[email=" + email + ", nickname=" + nickname + ", termsVersion=" + termsVersion + "]";
	}
}
