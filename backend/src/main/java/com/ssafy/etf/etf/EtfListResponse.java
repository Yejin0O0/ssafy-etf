package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import com.ssafy.etf.global.pagination.PageInfo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 일반 목록 한 페이지와 공개 종가 기준일 (API 규약 3절). */
public record EtfListResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<EtfListItem> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "종가 기준일. 다음 페이지 요청에 그대로 보낸다") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageInfo page) {
}
