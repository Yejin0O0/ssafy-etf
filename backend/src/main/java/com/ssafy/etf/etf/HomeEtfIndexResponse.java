package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 오늘의 INDEX 세트 (MVP-H02, ADR 0034). */
public record HomeEtfIndexResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "세트를 정한 KST 날짜") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "카드 순서대로 6장") List<HomeEtfIndexItem> items) {
}
