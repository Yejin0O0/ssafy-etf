package com.ssafy.etf.auth;

/**
 * 이메일 회원가입에 쓰는 값 (MVP-A01). 이메일은 받지 않고 인증 증표에 묶인 이메일을 쓴다.
 * 필수 동의 세 가지는 Controller가 먼저 확인한다.
 *
 * @param verificationProof 인증 증표 원문
 * @param password 비밀번호 원문
 * @param nickname 닉네임
 */
public record EmailSignup(String verificationProof, String password, String nickname) {

	@Override
	public String toString() {
		// 증표와 비밀번호 원문이 로그에 찍히지 않게 한다
		return "EmailSignup[nickname=" + nickname + "]";
	}
}
