package com.ssafy.etf.community;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 댓글 목록 응답 (MVP-C06). 페이지 없이 전체를 작성 시각·ID 오름차순으로 담는다(API 규약 3절). */
public record CommentListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CommentItem> items) {
}
