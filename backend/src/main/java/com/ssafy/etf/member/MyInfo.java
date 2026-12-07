package com.ssafy.etf.member;

/**
 * 내 정보 (MVP-A05).
 *
 * @param nickname 닉네임
 * @param loginType 로그인 방식
 * @param email 이메일 계정의 정규화한 이메일. 카카오 계정이면 {@code null}
 */
public record MyInfo(String nickname, LoginType loginType, String email) {
}
