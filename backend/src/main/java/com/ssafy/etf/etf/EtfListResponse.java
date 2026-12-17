package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 일반 목록 한 페이지와 공개 종가 기준일 (API 규약 3절). 자연어 검색이면 해석을 함께 담는다 (MVP-L10). */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record EtfListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<EtfListItem> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "종가 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageInfo page,
	@Schema(nullable = true,
		description = "자연어 검색이면 해석. 검색어가 없거나 종목 검색이면 null") SearchInterpretationResponse searchInterpretation) {
// @formatter:on
}
