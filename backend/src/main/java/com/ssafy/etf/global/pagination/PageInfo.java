package com.ssafy.etf.global.pagination;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 페이지네이션 메타 (API 규약 3절).
 */
public record PageInfo(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int number,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasNext,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalCount) {
}
