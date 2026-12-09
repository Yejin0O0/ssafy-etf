package com.ssafy.etf.member;

/**
 * 카카오 로그인에 필요한 카카오 계정 회원의 값.
 *
 * @param memberId 회원 ID
 * @param role 역할
 */
public record KakaoMember(long memberId, MemberRole role) {
}
