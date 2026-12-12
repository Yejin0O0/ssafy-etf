package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 실행 하나의 이력 기록 (data-pipeline.md 동시 실행 방지, Issue #179).
 */
class BatchRunContextTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final BatchAttempt PARENT = new BatchAttempt(BatchJob.INITIAL_LOAD, BASE_DATE,
		LocalDateTime.of(2026, 12, 4, 23, 30));
	private static final BatchAttempt CHILD = new BatchAttempt(BatchJob.KRX_BACKFILL, BASE_DATE,
		LocalDateTime.of(2026, 12, 4, 23, 31));

	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final BatchRunContext context = new BatchRunContext(logService);

	@Test
	@DisplayName("실패 기록을 남기지 못한 시도가 있으면 나머지를 모두 기록한 뒤 그 시도를 담은 예외를 던진다")
	void reportsUnrecordedAttemptsAfterRecordingTheRest() {
		when(logService.start(BatchJob.INITIAL_LOAD, BASE_DATE)).thenReturn(PARENT);
		when(logService.start(BatchJob.KRX_BACKFILL, BASE_DATE)).thenReturn(CHILD);
		context.start(BatchJob.INITIAL_LOAD, BASE_DATE);
		context.start(BatchJob.KRX_BACKFILL, BASE_DATE);
		IllegalStateException dbError = new IllegalStateException("DB 오류");
		doThrow(dbError).when(logService).fail(eq(PARENT), anyString());

		assertThatThrownBy(() -> context.failOpenAttempts("작업 예외로 중단"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining(PARENT.toString())
			.hasMessageNotContaining(CHILD.toString())
			.satisfies(e -> assertThat(e.getSuppressed()).containsExactly(dbError));
		verify(logService).fail(CHILD, "작업 예외로 중단");
	}

	@Test
	@DisplayName("이 실행이 열지 않은 시도는 끝낼 수 없다")
	void rejectsFinishingForeignAttempt() {
		assertThatThrownBy(() -> context.finish(PARENT, BatchResult.success(1, 1, 0)))
			.isInstanceOf(IllegalStateException.class);
		verify(logService, never()).finish(any(), any());
	}

	@Test
	@DisplayName("끝낸 시도는 heartbeat 대상에서 빠진다")
	void finishedAttemptLeavesHeartbeat() {
		when(logService.start(BatchJob.INITIAL_LOAD, BASE_DATE)).thenReturn(PARENT);
		when(logService.start(BatchJob.KRX_BACKFILL, BASE_DATE)).thenReturn(CHILD);
		context.start(BatchJob.INITIAL_LOAD, BASE_DATE);
		BatchAttempt child = context.start(BatchJob.KRX_BACKFILL, BASE_DATE);

		context.finish(child, BatchResult.success(1, 1, 0));
		context.touchHeartbeat();

		verify(logService).touchHeartbeat(List.of(PARENT));
	}
}
