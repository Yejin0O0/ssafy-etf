package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 공통 실행 잠금을 가진 실행 하나 (Issue #240).
 */
@Schema(description = "공통 실행 잠금을 가진 실행")
public record BatchRunResponse(
	@Schema(description = TYPE, example = "DAILY_COLLECTION") BatchRunType type,
	@Schema(description = "일상 수집은 목표 거래일, 초기 적재는 적재 시작일", example = "2026-12-11") LocalDate baseDate,
	@Schema(description = "실행 시작 시각(한국 시각)", example = "2026-12-14T08:30:00+09:00") OffsetDateTime startedAt) {

	private static final String TYPE = "실행 종류. DAILY_COLLECTION(일상 수집), INITIAL_LOAD(초기 적재)";

	static BatchRunResponse of(BatchRun run) {
		return new BatchRunResponse(BatchRunType.of(run.job()), run.baseDate(),
			run.startedAt().atZone(TradingCalendar.KOREA).toOffsetDateTime());
	}
}
