package com.ssafy.etf.community;

import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

/**
 * 게시글 목록 응답 (API 규약 3절).
 */
public record PostListResponse(List<PostSummaryItem> items, PageInfo page) {
}
