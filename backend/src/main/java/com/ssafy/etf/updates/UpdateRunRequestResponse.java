package com.ssafy.etf.updates;

import java.time.OffsetDateTime;

import com.ssafy.etf.datacollect.BatchJob;
import com.ssafy.etf.datacollect.BatchStartResult;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * ETF 소식 작업 수동 실행 요청의 결과 (data-pipeline.md 'ETF 소식 수집', Issue #346).
 */
@Schema(description = "ETF 소식 작업 수동 실행 요청 결과")
public record UpdateRunRequestResponse(
	@Schema(description = "이번 요청으로 실행을 시작했는지. false면 다른 ETF 소식 작업이 돌고 있어 시작하지 않았다", example = "true") boolean accepted,
	@Schema(description = "accepted가 true면 이번에 시작한 작업, false면 지금 돌고 있는 작업. "
		+ "UPDATE_COMPANY_SYNC(기업 연결표 동기화), DART_COLLECT(공시 수집: DART 다음 SEC)", example = "DART_COLLECT") BatchJob job,
	@Schema(description = "그 작업의 시작 시각(한국 시각)", example = "2026-12-18T07:00:00+09:00") OffsetDateTime startedAt) {

	static UpdateRunRequestResponse of(BatchStartResult result) {
		return switch (result) {
			case BatchStartResult.Started started -> new UpdateRunRequestResponse(true, started.run().job(),
				started.run().startedAt().atZone(UpdateWindow.KOREA).toOffsetDateTime());
			case BatchStartResult.AlreadyRunning running -> new UpdateRunRequestResponse(false, running.running().job(),
				running.running().startedAt().atZone(UpdateWindow.KOREA).toOffsetDateTime());
		};
	}
}
