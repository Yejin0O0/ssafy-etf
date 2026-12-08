package com.ssafy.etf.member;

import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 팔로워·팔로잉 목록 응답 (MVP-C19, API 규약 3절 '페이지 번호 목록'). */
public record FollowMemberListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<FollowMemberItem> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageInfo page) {
}
