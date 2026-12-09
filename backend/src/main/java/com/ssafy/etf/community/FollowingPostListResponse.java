package com.ssafy.etf.community;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 커뮤니티 팔로잉 탭 글 목록 응답 (MVP-C20, API 규약 3절).
 */
public record FollowingPostListResponse(
	@Schema(requiredMode = REQUIRED) List<PostSummaryItem> items,
	@Schema(requiredMode = REQUIRED) PageInfo page,
	@Schema(requiredMode = REQUIRED, description = "로그인한 회원이 지금 팔로우 중인 회원 수(탈퇴한 회원 제외). 0이면 '팔로우한 회원이 없어요', "
		+ "0보다 크고 page.totalCount가 0이면 '아직 글이 없어요'", example = "3") long followingCount) {
}
