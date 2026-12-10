package com.ssafy.etf.member;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 내 정보 (MVP-A05).
 *
 * @param memberId 회원 ID. 내 회원 페이지와 팔로워·팔로잉 목록 주소에 쓴다
 * @param nickname 닉네임
 * @param loginType 로그인 방식
 * @param email 이메일 계정의 이메일. 카카오 계정이면 {@code null}
 * @param followerCount 나를 팔로우하는 회원 수
 * @param followingCount 내가 팔로우하는 회원 수
 */
public record MyInfoResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, example = "1") long memberId,
	@Schema(requiredMode = RequiredMode.REQUIRED, example = "투자자") String nickname,
	@Schema(requiredMode = RequiredMode.REQUIRED) LoginType loginType,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true, description = "이메일 계정만 있다. 카카오 계정이면 null", example = "user@example.com") String email,
	@Schema(requiredMode = RequiredMode.REQUIRED) long followerCount,
	@Schema(requiredMode = RequiredMode.REQUIRED) long followingCount) {

	static MyInfoResponse from(MyInfo info) {
		return new MyInfoResponse(info.memberId(), info.nickname(), info.loginType(), info.email(),
			info.followerCount(), info.followingCount());
	}
}
