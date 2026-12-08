package com.ssafy.etf.member;

/**
 * 팔로우·언팔로우 뒤의 상태. 화면은 이 값으로 버튼과 수를 맞춘다(MVP-C18).
 *
 * @param following 요청한 회원이 대상을 팔로우 중인지
 * @param followerCount 대상 회원의 팔로워 수
 */
public record FollowStatus(boolean following, long followerCount) {
}
