package com.ssafy.etf.community;

import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 게시글 목록 응답 (API 규약 3절).
 */
public record PostListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PostSummaryItem> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageInfo page) {
}
