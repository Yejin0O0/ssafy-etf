package com.ssafy.etf.member;

/**
 * 내 정보 (MVP-A05).
 *
 * @param memberId 회원 ID. 내 회원 페이지(MVP-C17)와 팔로워·팔로잉 목록(MVP-C19)으로 갈 때 쓴다
 * @param nickname 닉네임
 * @param loginType 로그인 방식
 * @param email 이메일 계정의 정규화한 이메일. 카카오 계정이면 {@code null}
 * @param followerCount 나를 팔로우하는 회원 수
 * @param followingCount 내가 팔로우하는 회원 수
 */
public record MyInfo(long memberId, String nickname, LoginType loginType, String email, long followerCount,
	long followingCount) {
}
