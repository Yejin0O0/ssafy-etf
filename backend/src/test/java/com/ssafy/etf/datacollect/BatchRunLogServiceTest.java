package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.support.MutableClock;

/**
 * 수집 이력 기록 (data-pipeline.md 수집 이력·작업 상태와 복구, Issue #179).
 */
class BatchRunLogServiceTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final Instant NOW = Instant.parse("2026-12-04T23:30:00Z");

	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final BatchFailedItemMapper failedItemMapper = mock(BatchFailedItemMapper.class);
	private final BatchRunLogService service = new BatchRunLogService(runLogMapper, failedItemMapper,
		new MutableClock(NOW));

	@Test
	@DisplayName("서버 시작 때 남아 있던 RUNNING 이력을 서버 종료로 중단된 FAILED로 바꾼다")
	void recoverInterruptedRuns() {
		new BatchRunRecovery(service).afterSingletonsInstantiated();

		verify(runLogMapper).failRunning("서버 종료로 중단", NOW);
	}

	@Test
	@DisplayName("heartbeat는 지금 시각으로 갱신한다")
	void touchHeartbeatUsesClock() {
		service.touchHeartbeat();

		verify(runLogMapper).touchHeartbeat(NOW);
	}

	@Test
	@DisplayName("실패 사유는 칼럼 길이(1,000자)에 맞춰 자른다")
	void truncatesLongErrorMessage() {
		String longMessage = "가".repeat(1200);
		when(runLogMapper.finish(any(), any(), any(), any())).thenReturn(1);

		service.finish(BatchJob.RISK_CALC, BASE_DATE, BatchResult.failed(null, longMessage));
		service.recordFailedItem(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL,
			longMessage);
		service.failRunning(longMessage);

		BatchResult truncated = BatchResult.failed(null, "가".repeat(1000));
		verify(runLogMapper).finish(BatchJob.RISK_CALC, BASE_DATE, truncated, NOW);
		verify(failedItemMapper).upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL,
			"가".repeat(1000), NOW);
		verify(runLogMapper).failRunning(eq("가".repeat(1000)), eq(NOW));
	}

	@Test
	@DisplayName("시작 기록이 없는 작업을 끝내려 하면 결과를 버리지 않고 예외를 던진다")
	void finishWithoutStartFails() {
		BatchResult result = BatchResult.success(1, 1, 0);

		assertThatThrownBy(() -> service.finish(BatchJob.KRX_DAILY, BASE_DATE, result))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("다시 받아 성공한 종목은 실패 종목에서 지운다")
	void clearFailedItemDeletesRow() {
		service.clearFailedItem(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");

		verify(failedItemMapper).delete(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");
	}
}
