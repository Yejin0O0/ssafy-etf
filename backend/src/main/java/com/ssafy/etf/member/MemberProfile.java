package com.ssafy.etf.member;

/**
 * 회원 정보 화면에 보여 줄 값 (MVP-A05).
 *
 * @param email 이메일 계정만 있다. 카카오 계정은 {@code null}
 */
public record MemberProfile(String nickname, LoginType loginType, String email) {
}
