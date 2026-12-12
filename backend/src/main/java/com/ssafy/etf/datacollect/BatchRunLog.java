package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * {@code batch_run_log} 한 행 (data-pipeline.md 수집 이력). 시각은 DB에 저장한 UTC 벽시계 값이다.
 */
public record BatchRunLog(BatchJob jobName, LocalDate baseDate, BatchStatus status, Integer totalCount,
	Integer successCount, Integer failCount, BatchErrorType errorType, String errorMessage, int retryCount,
	LocalDateTime startedAt, LocalDateTime heartbeatAt, LocalDateTime finishedAt) {
}
