package com.ssafy.etf.member;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/** 공개 회원 정보만 담는다. 로그인 방식과 이메일은 포함하지 않는다. */
public record MemberPageResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED) long memberId,
	@Schema(requiredMode = RequiredMode.REQUIRED) String nickname,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true, description = "유형. 연동 전 null") String profileType,
	@Schema(requiredMode = RequiredMode.REQUIRED) long followerCount,
	@Schema(requiredMode = RequiredMode.REQUIRED) long followingCount,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true, description = "비회원·본인은 null") Boolean following) {
}
