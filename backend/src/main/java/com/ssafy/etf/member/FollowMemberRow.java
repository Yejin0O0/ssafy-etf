package com.ssafy.etf.member;

/** 팔로워·팔로잉 목록의 한 행 (MVP-C19). 공개 정보만 담는다. */
public record FollowMemberRow(long memberId, String nickname, String profileType) {
}
