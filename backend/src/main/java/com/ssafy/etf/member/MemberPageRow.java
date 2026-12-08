package com.ssafy.etf.member;

public record MemberPageRow(long memberId, String nickname, String profileType, long followerCount,
	long followingCount) {
}
