package com.ssafy.etf.member;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 팔로우·언팔로우 결과. 화면은 응답 전에 버튼과 수를 미리 바꾸지 않고 이 값으로 맞춘다(MVP-C18).
 */
public record FollowResponse(
	@Schema(requiredMode = REQUIRED, description = "요청한 회원이 대상 회원을 팔로우 중인지", example = "true") boolean following,
	@Schema(requiredMode = REQUIRED, description = "대상 회원의 팔로워 수(탈퇴한 회원 제외)", example = "12") long followerCount) {

	static FollowResponse from(FollowStatus status) {
		return new FollowResponse(status.following(), status.followerCount());
	}
}
