package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Service;

/**
 * 수집 이력({@code batch_run_log})과 실패 종목({@code batch_failed_item})을 남긴다 (data-pipeline.md 수집 이력).
 * 이력은 (작업, 기준일)마다 한 행이고, 재실행하면 같은 행을 갱신한다.
 */
@Service
public class BatchRunLogService {

	/** 서버가 다시 켜졌을 때 남아 있던 RUNNING 이력에 남기는 사유 */
	static final String SERVER_SHUTDOWN_REASON = "서버 종료로 중단";

	/** {@code error_message} 칼럼 길이 */
	private static final int MAX_ERROR_MESSAGE_LENGTH = 1000;

	private final BatchRunLogMapper runLogMapper;
	private final BatchFailedItemMapper failedItemMapper;
	private final Clock clock;

	public BatchRunLogService(BatchRunLogMapper runLogMapper, BatchFailedItemMapper failedItemMapper, Clock clock) {
		this.runLogMapper = runLogMapper;
		this.failedItemMapper = failedItemMapper;
		this.clock = clock;
	}

	/** 작업을 RUNNING으로 남긴다. 공통 실행 잠금을 가진 실행 안에서만 부른다 */
	public void start(BatchJob job, LocalDate baseDate) {
		runLogMapper.start(job, baseDate, clock.instant());
	}

	public void finish(BatchJob job, LocalDate baseDate, BatchResult result) {
		BatchResult stored = new BatchResult(result.status(), result.totalCount(), result.successCount(),
			result.failCount(), result.errorType(), truncate(result.errorMessage()));
		if (runLogMapper.finish(job, baseDate, stored, clock.instant()) == 0) {
			throw new IllegalStateException("시작 기록이 없는 작업은 끝낼 수 없다: " + job + ", " + baseDate);
		}
	}

	public void recordFailedItem(BatchJob job, LocalDate baseDate, String ticker, BatchErrorType errorType,
		String errorMessage) {
		failedItemMapper.upsert(job, baseDate, ticker, errorType, truncate(errorMessage), clock.instant());
	}

	/** 다시 받아 성공한 종목을 실패 종목에서 지운다 */
	public void clearFailedItem(BatchJob job, LocalDate baseDate, String ticker) {
		failedItemMapper.delete(job, baseDate, ticker);
	}

	void touchHeartbeat() {
		runLogMapper.touchHeartbeat(clock.instant());
	}

	/** 남은 RUNNING 이력을 모두 FAILED로 바꾼다 */
	void failRunning(String reason) {
		runLogMapper.failRunning(truncate(reason), clock.instant());
	}

	void recoverInterruptedRuns() {
		failRunning(SERVER_SHUTDOWN_REASON);
	}

	private static String truncate(String message) {
		if (message == null || message.length() <= MAX_ERROR_MESSAGE_LENGTH) {
			return message;
		}
		return message.substring(0, MAX_ERROR_MESSAGE_LENGTH);
	}
}
