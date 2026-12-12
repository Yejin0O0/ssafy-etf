package com.ssafy.etf.datacollect;

import java.time.Instant;
import java.time.LocalDate;

/**
 * {@code batch_run_log} 한 행 (data-pipeline.md 수집 이력).
 */
public record BatchRunLog(BatchJob jobName, LocalDate baseDate, BatchStatus status, Integer totalCount,
	Integer successCount, Integer failCount, BatchErrorType errorType, String errorMessage, int retryCount,
	Instant startedAt, Instant heartbeatAt, Instant finishedAt) {
}
