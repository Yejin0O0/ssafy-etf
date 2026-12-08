package com.ssafy.etf.member;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/** 팔로워·팔로잉 목록의 한 행 (MVP-C19). 닉네임과 작성자 캐릭터만 보여준다. */
public record FollowMemberItem(
	@Schema(requiredMode = RequiredMode.REQUIRED) long memberId,
	@Schema(requiredMode = RequiredMode.REQUIRED) String nickname,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true, description = "유형. 연동 전 null") String profileType) {
}
