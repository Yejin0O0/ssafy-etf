package com.ssafy.etf.datacollect;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 배치 수동 실행 요청의 결과 (Issue #240, data-pipeline.md 동시 실행 방지).
 */
@Schema(description = "배치 수동 실행 요청 결과")
public record BatchRunRequestResponse(
	@Schema(description = "이번 요청으로 실행을 시작했는지. false면 다른 실행이 돌고 있어 시작하지 않았다", example = "true") boolean accepted,
	@Schema(description = "accepted가 true면 이번에 시작한 실행, false면 지금 돌고 있는 실행") BatchRunResponse run) {

	static BatchRunRequestResponse of(BatchStartResult result) {
		return switch (result) {
			case BatchStartResult.Started started ->
				new BatchRunRequestResponse(true, BatchRunResponse.of(started.run()));
			case BatchStartResult.AlreadyRunning running ->
				new BatchRunRequestResponse(false, BatchRunResponse.of(running.running()));
		};
	}
}
