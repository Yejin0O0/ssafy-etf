package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Collection;

import org.springframework.stereotype.Service;

/**
 * 수집 이력({@code batch_run_log})과 실패 종목({@code batch_failed_item})을 남긴다 (data-pipeline.md 수집 이력).
 * 이력은 (작업, 기준일)마다 한 행이고, 재실행하면 같은 행을 갱신한다. 배치 작업은 이 서비스를 직접 쓰지 않고
 * {@link BatchRunContext}로 쓴다. 시각은 UTC로 저장한다(data-pipeline.md 시간대).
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

	BatchAttempt start(BatchJob job, LocalDate baseDate) {
		LocalDateTime now = now();
		runLogMapper.start(job, baseDate, now);
		return new BatchAttempt(job, baseDate, now);
	}

	/** 시도가 시작한 RUNNING 행이 없으면(다른 시도가 다시 시작했거나 이미 끝났으면) 기존 이력을 덮지 않고 예외를 던진다 */
	void finish(BatchAttempt attempt, BatchResult result) {
		BatchResult stored = new BatchResult(result.status(), result.totalCount(), result.successCount(),
			result.failCount(), result.errorType(), truncate(result.errorMessage()), result.unidentifiedCount());
		if (runLogMapper.finish(attempt, stored, now()) == 0) {
			throw new IllegalStateException("끝낼 RUNNING 이력이 없다: " + attempt);
		}
	}

	void recordFailedItem(BatchJob job, LocalDate baseDate, String ticker, BatchErrorType errorType,
		String errorMessage) {
		failedItemMapper.upsert(job, baseDate, ticker, errorType, truncate(errorMessage), now());
	}

	void clearFailedItem(BatchJob job, LocalDate baseDate, String ticker) {
		failedItemMapper.delete(job, baseDate, ticker);
	}

	void touchHeartbeat(Collection<BatchAttempt> attempts) {
		LocalDateTime now = now();
		attempts.forEach(attempt -> runLogMapper.touchHeartbeat(attempt, now));
	}

	void fail(BatchAttempt attempt, String reason) {
		runLogMapper.fail(attempt, truncate(reason), now());
	}

	/** 서버 시작 때 이전 프로세스가 남긴 RUNNING 이력을 모두 FAILED로 바꾼다 */
	void recoverInterruptedRuns() {
		runLogMapper.failAllRunning(SERVER_SHUTDOWN_REASON, now());
	}

	/** DATETIME(6)에 그대로 들어가도록 마이크로초까지 자른 UTC 벽시계 시각. 시도를 시작 시각으로 가르므로 저장값과 같아야 한다 */
	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}

	private static String truncate(String message) {
		if (message == null || message.length() <= MAX_ERROR_MESSAGE_LENGTH) {
			return message;
		}
		return message.substring(0, MAX_ERROR_MESSAGE_LENGTH);
	}
}
