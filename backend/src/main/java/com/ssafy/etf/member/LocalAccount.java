package com.ssafy.etf.member;

/**
 * 저장된 이메일 계정. 로그인(MVP-A02)이 비밀번호를 확인할 때 쓴다.
 *
 * @param memberId 회원 ID
 * @param role 회원 역할. 로그인 토큰에 담는다
 * @param passwordHash BCrypt 해시
 */
public record LocalAccount(long memberId, MemberRole role, String passwordHash) {

	@Override
	public String toString() {
		return "LocalAccount[memberId=" + memberId + "]";
	}
}
