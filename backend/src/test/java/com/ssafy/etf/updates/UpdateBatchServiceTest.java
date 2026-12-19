package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.scheduling.TaskScheduler;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.BatchJob;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchRunLogService;
import com.ssafy.etf.datacollect.BatchRunLogStubs;
import com.ssafy.etf.datacollect.BatchRunner;
import com.ssafy.etf.datacollect.BatchStartResult;
import com.ssafy.etf.datacollect.BatchStatus;
import com.ssafy.etf.support.MutableClock;

/**
 * ETF 소식 작업 실행 (data-pipeline.md 'ETF 소식 수집', Issue #346). 지금은 2026-12-18 07:00(한국 시각)이다.
 */
class UpdateBatchServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-17T22:00:00Z"));
	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final TaskScheduler scheduler = mock(TaskScheduler.class);
	private final DartCollectService dart = mock(DartCollectService.class);
	private final SecCollectService sec = mock(SecCollectService.class);
	private final UpdateCompanySyncService sync = mock(UpdateCompanySyncService.class);
	private final BokRateCollectService bok = mock(BokRateCollectService.class);
	private final UpdateExplainService explain = mock(UpdateExplainService.class);
	private final UpdateCleanupService cleanup = mock(UpdateCleanupService.class);
	private ExecutorService etfExecutor;
	private ExecutorService updateExecutor;
	private BatchRunner etfRunner;
	private UpdateBatchService service;

	@BeforeEach
	void setUp() {
		etfExecutor = Executors.newSingleThreadExecutor();
		updateExecutor = Executors.newSingleThreadExecutor();
		ScheduledFuture<?> heartbeat = mock(ScheduledFuture.class);
		doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), any(Instant.class),
			any(Duration.class));
		BatchRunLogStubs.stubStart(logService, LocalDateTime.of(2026, 12, 18, 7, 0));
		etfRunner = new BatchRunner(etfExecutor, scheduler, logService, clock);
		service = new UpdateBatchService(new BatchRunner(updateExecutor, scheduler, logService, clock), sync, dart,
			sec, bok, explain, cleanup, clock);
	}

	@AfterEach
	void tearDown() {
		etfExecutor.shutdownNow();
		updateExecutor.shutdownNow();
	}

	@Test
	@DisplayName("ETF 데이터 작업이 돌고 있어도 소식 수집은 따로 잠금을 잡아 시작한다. 소식 작업끼리는 하나만 돈다")
	void usesSeparateLock() throws InterruptedException {
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch updateRelease = new CountDownLatch(1);
		given(dart.collect()).willAnswer(invocation -> {
			updateRelease.await(5, TimeUnit.SECONDS);
			return BatchResult.success(0, 0, 0);
		});
		given(sec.collect()).willReturn(BatchResult.success(0, 0, 0));
		etfRunner.start(BatchJob.DAILY_PUBLISH, TODAY, context -> await(release));

		BatchStartResult first = service.startDisclosureCollection();
		BatchStartResult second = service.startCompanySync();

		assertThat(first).isInstanceOf(BatchStartResult.Started.class);
		assertThat(second).isInstanceOfSatisfying(BatchStartResult.AlreadyRunning.class,
			running -> assertThat(running.running().job()).isEqualTo(BatchJob.DART_COLLECT));
		updateRelease.countDown();
		release.countDown();
	}

	@Test
	@DisplayName("공시 수집은 DART 다음 SEC를 돌고, DART가 실패해도 SEC는 돈다. 이력의 기준일은 한국 날짜다")
	void runsDartThenSec() {
		BatchResult failed = new BatchResult(BatchStatus.FAILED, 0, 0, null, BatchErrorType.AUTH_REQUEST, "x");
		given(dart.collect()).willReturn(failed);
		given(sec.collect()).willReturn(BatchResult.success(1, 1, 0));
		given(explain.explainCollected()).willReturn(BatchResult.success(1, 1, 0));

		service.startDisclosureCollection();

		InOrder order = inOrder(logService, dart, sec, explain);
		BatchRunLogStubs.verifyStarted(order, logService, BatchJob.DART_COLLECT, TODAY);
		order.verify(dart, timeout(5000)).collect();
		BatchRunLogStubs.verifyFinished(order, logService, BatchJob.DART_COLLECT, failed);
		BatchRunLogStubs.verifyStarted(order, logService, BatchJob.SEC_COLLECT, TODAY);
		order.verify(sec, timeout(5000)).collect();
		BatchRunLogStubs.verifyStarted(order, logService, BatchJob.UPDATE_EXPLAIN, TODAY);
		order.verify(explain, timeout(5000)).explainCollected();
	}

	@Test
	@DisplayName("SEC 이력 기록이 실패해도 수집 바로 뒤 소식 해설은 돈다")
	void secLogFailureDoesNotStopExplanation() {
		given(dart.collect()).willReturn(BatchResult.success(1, 1, 0));
		given(sec.collect()).willReturn(BatchResult.success(1, 1, 0));
		given(explain.explainCollected()).willReturn(BatchResult.success(0, 0, 0));
		BatchRunLogStubs.stubFinishFails(logService, BatchJob.SEC_COLLECT);

		service.startDisclosureCollection();

		verify(explain, timeout(5000)).explainCollected();
	}

	@Test
	@DisplayName("소식 해설 수동 실행은 대상이 없으면 COLLECTED 소식을, 있으면 그 대상을 다시 만든다. 보관 정리도 소식 잠금으로 돈다")
	void startsExplanationAndCleanup() throws InterruptedException {
		given(explain.regenerate(UpdateRegeneration.FALLBACK)).willReturn(BatchResult.success(0, 0, 0));
		given(explain.explainCollected()).willReturn(BatchResult.success(0, 0, 0));
		given(cleanup.cleanup()).willReturn(BatchResult.success(0, 0, 0));

		assertThat(service.startExplanation(UpdateRegeneration.FALLBACK)).isInstanceOf(BatchStartResult.Started.class);
		verify(explain, timeout(5000)).regenerate(UpdateRegeneration.FALLBACK);
		awaitIdle();
		service.startExplanation(null);
		verify(explain, timeout(5000)).explainCollected();
		awaitIdle();
		service.startCleanup();
		verify(cleanup, timeout(5000)).cleanup();
	}

	/** 앞 작업이 잠금을 풀 때까지 기다린다 */
	private void awaitIdle() throws InterruptedException {
		CountDownLatch idle = new CountDownLatch(1);
		updateExecutor.submit(idle::countDown);
		idle.await(5, TimeUnit.SECONDS);
	}

	@Test
	@DisplayName("18:00 실행은 DART·SEC 다음 기준금리(BOK_RATE)를 한 잠금 안에서 돌고, 공시 수집이 실패해도 기준금리는 돈다")
	void eveningRunsBaseRateAfterDisclosures() {
		BatchResult failed = new BatchResult(BatchStatus.FAILED, 0, 0, null, BatchErrorType.AUTH_REQUEST, "x");
		given(dart.collect()).willReturn(failed);
		given(sec.collect()).willReturn(failed);
		given(bok.collect()).willReturn(BatchResult.success(1, 1, 0));

		service.startEveningCollection();

		InOrder order = inOrder(logService, dart, sec, bok);
		order.verify(dart, timeout(5000)).collect();
		order.verify(sec, timeout(5000)).collect();
		BatchRunLogStubs.verifyStarted(order, logService, BatchJob.BOK_RATE, TODAY);
		order.verify(bok, timeout(5000)).collect();
	}

	@Test
	@DisplayName("기준금리 수집만 따로 돌릴 수 있고, 다른 소식 작업이 돌고 있으면 시작하지 않는다")
	void runsBaseRateAlone() throws InterruptedException {
		CountDownLatch release = new CountDownLatch(1);
		given(bok.collect()).willAnswer(invocation -> {
			release.await(5, TimeUnit.SECONDS);
			return BatchResult.success(0, 0, 0);
		});

		BatchStartResult first = service.startBaseRateCollection();
		BatchStartResult second = service.startDisclosureCollection();

		assertThat(first).isInstanceOf(BatchStartResult.Started.class);
		assertThat(second).isInstanceOfSatisfying(BatchStartResult.AlreadyRunning.class,
			running -> assertThat(running.running().job()).isEqualTo(BatchJob.BOK_RATE));
		release.countDown();
		verify(bok, timeout(5000)).collect();
		verifyNoInteractions(dart);
	}

	@Test
	@DisplayName("DART 이력 기록이 실패해도 SEC 수집은 돌고, 열린 DART 시도는 실패로 남는다")
	void dartLogFailureDoesNotStopSec() {
		given(dart.collect()).willReturn(BatchResult.success(1, 1, 0));
		given(sec.collect()).willReturn(BatchResult.success(1, 1, 0));
		BatchRunLogStubs.stubFinishFails(logService, BatchJob.DART_COLLECT);

		service.startDisclosureCollection();

		verify(sec, timeout(5000)).collect();
		BatchRunLogStubs.verifyFailed(logService, BatchJob.DART_COLLECT);
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("테스트 대기 시간 초과");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
