package com.ssafy.etf.interestetf;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 관심 ETF 목록과 공개 종가 기준일. */
public record InterestEtfListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<InterestEtfListItem> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "종가 기준일") LocalDate baseDate) {
}
