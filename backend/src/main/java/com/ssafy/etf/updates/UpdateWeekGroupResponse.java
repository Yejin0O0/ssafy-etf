package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 전체 소식의 주 묶음 한 줄 (UPD-04). 한국 시간 월~일 한 주의 신규 상장 또는 상장폐지다. 최근 7일 안의 소식만 센다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateWeekGroupResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "LISTING 또는 DELISTING")
	UpdateType updateType,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "그 주 월요일. '이번 주'인지는 FE가 정한다")
	LocalDate weekStart,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "그 주 소식 중 가장 늦은 발표일. 줄의 날짜와 정렬에 쓴다")
	LocalDate latestPublishedDate,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "ETF 목록. 이름은 ETF 상세로 간다")
	List<UpdateEtfResponse> etfs) {
// @formatter:on
}
