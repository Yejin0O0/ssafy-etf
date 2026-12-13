package com.ssafy.etf.datacollect;

/**
 * 실행 요청의 결과 (data-pipeline.md 동시 실행 방지).
 */
public sealed interface BatchStartResult {

	/** 잠금을 얻어 작업을 뒤에서 시작했다 */
	record Started(BatchRun run) implements BatchStartResult {
	}

	/** 다른 실행이 잠금을 가지고 있어 시작하지 않았다 */
	record AlreadyRunning(BatchRun running) implements BatchStartResult {
	}
}
