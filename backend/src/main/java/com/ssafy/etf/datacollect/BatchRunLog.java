package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * {@code batch_run_log} 한 행 (data-pipeline.md 수집 이력). 시각은 DB에 저장한 UTC 벽시계 값이다. {@code unidentifiedCount}는 KRX
 * 수집이 종목코드를 알 수 없어 제외한 행 수이고, 다른 작업은 {@code null}이다.
 */
public record BatchRunLog(BatchJob jobName, LocalDate baseDate, BatchStatus status, Integer totalCount,
	Integer successCount, Integer failCount, BatchErrorType errorType, String errorMessage, int retryCount,
	LocalDateTime startedAt, LocalDateTime heartbeatAt, LocalDateTime finishedAt, Integer unidentifiedCount) {

	/** 식별 불가 행 수를 세지 않는 작업의 이력 */
	public BatchRunLog(BatchJob jobName, LocalDate baseDate, BatchStatus status, Integer totalCount,
		Integer successCount, Integer failCount, BatchErrorType errorType, String errorMessage, int retryCount,
		LocalDateTime startedAt, LocalDateTime heartbeatAt, LocalDateTime finishedAt) {
		this(jobName, baseDate, status, totalCount, successCount, failCount, errorType, errorMessage, retryCount,
			startedAt, heartbeatAt, finishedAt, null);
	}
}
