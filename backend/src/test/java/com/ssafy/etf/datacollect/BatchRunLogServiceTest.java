package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.support.MutableClock;

/**
 * 수집 이력 기록 (data-pipeline.md 수집 이력·작업 상태와 복구·시간대, Issue #179).
 */
class BatchRunLogServiceTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	/** 나노초까지 있는 시각. 저장은 마이크로초까지다 */
	private static final Instant NOW = Instant.parse("2026-12-04T23:30:00.123456789Z");
	private static final LocalDateTime NOW_UTC = LocalDateTime.of(2026, 12, 4, 23, 30, 0, 123_456_000);

	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final BatchFailedItemMapper failedItemMapper = mock(BatchFailedItemMapper.class);
	private final BatchRunLogService service = new BatchRunLogService(runLogMapper, failedItemMapper,
		new MutableClock(NOW));

	@Test
	@DisplayName("서버 시작 때 남아 있던 RUNNING 이력을 서버 종료로 중단된 FAILED로 바꾼다")
	void recoverInterruptedRuns() {
		new BatchRunRecovery(service).afterSingletonsInstantiated();

		verify(runLogMapper).failAllRunning("서버 종료로 중단", NOW_UTC);
	}

	@Test
	@DisplayName("시작 시각은 UTC 벽시계 값을 마이크로초까지 잘라 저장하고, 그 값으로 이번 시도를 가른다")
	void startUsesUtcMicros() {
		BatchAttempt attempt = service.start(BatchJob.KRX_DAILY, BASE_DATE);

		verify(runLogMapper).start(BatchJob.KRX_DAILY, BASE_DATE, NOW_UTC);
		assertThat(attempt).isEqualTo(new BatchAttempt(BatchJob.KRX_DAILY, BASE_DATE, NOW_UTC));
	}

	@Test
	@DisplayName("heartbeat는 받은 시도마다 지금 시각으로 갱신한다")
	void touchHeartbeatPerAttempt() {
		BatchAttempt parent = new BatchAttempt(BatchJob.INITIAL_LOAD, BASE_DATE, NOW_UTC);
		BatchAttempt child = new BatchAttempt(BatchJob.KRX_BACKFILL, BASE_DATE, NOW_UTC);

		service.touchHeartbeat(List.of(parent, child));

		verify(runLogMapper).touchHeartbeat(parent, NOW_UTC);
		verify(runLogMapper).touchHeartbeat(child, NOW_UTC);
	}

	@Test
	@DisplayName("실패 사유는 칼럼 길이(1,000자)에 맞춰 자른다")
	void truncatesLongErrorMessage() {
		String longMessage = "가".repeat(1200);
		BatchAttempt attempt = new BatchAttempt(BatchJob.RISK_CALC, BASE_DATE, NOW_UTC);
		when(runLogMapper.finish(any(), any(), any())).thenReturn(1);

		service.finish(attempt, BatchResult.failed(null, longMessage));
		service.recordFailedItem(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL,
			longMessage);
		service.fail(attempt, longMessage);

		verify(runLogMapper).finish(attempt, BatchResult.failed(null, "가".repeat(1000)), NOW_UTC);
		verify(failedItemMapper).upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL,
			"가".repeat(1000), NOW_UTC);
		verify(runLogMapper).fail(attempt, "가".repeat(1000), NOW_UTC);
	}

	@Test
	@DisplayName("끝낼 RUNNING 이력이 없으면 기존 이력을 덮지 않고 예외를 던진다")
	void finishWithoutRunningRowFails() {
		BatchAttempt attempt = new BatchAttempt(BatchJob.KRX_DAILY, BASE_DATE, NOW_UTC);
		BatchResult result = BatchResult.success(1, 1, 0);

		assertThatThrownBy(() -> service.finish(attempt, result)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("다시 받아 성공한 종목은 실패 종목에서 지운다")
	void clearFailedItemDeletesRow() {
		service.clearFailedItem(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");

		verify(failedItemMapper).delete(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");
	}
}
