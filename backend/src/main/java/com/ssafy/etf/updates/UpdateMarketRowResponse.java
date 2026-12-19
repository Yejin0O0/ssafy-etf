package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 전체 소식 한 줄 (UPD-04). [더 보기]는 이 줄 단위로 10줄씩 센다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateMarketRowResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "줄 종류")
	UpdateMarketRowType type,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "UPDATE만")
	UpdateListItemResponse update,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "WEEK_GROUP만")
	UpdateWeekGroupResponse weekGroup) {
// @formatter:on
}
