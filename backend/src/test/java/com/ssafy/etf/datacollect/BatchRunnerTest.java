package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import com.ssafy.etf.datacollect.BatchStartResult.AlreadyRunning;
import com.ssafy.etf.datacollect.BatchStartResult.Started;
import com.ssafy.etf.support.MutableClock;

/**
 * 공통 실행 잠금과 heartbeat (data-pipeline.md 동시 실행 방지, Issue #179). 스프링 없이 실제 스레드로 확인한다.
 */
class BatchRunnerTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final Instant NOW = Instant.parse("2026-12-04T23:30:00Z");

	/** 할 일이 없는 작업 */
	private static final BatchWork NO_WORK = BatchRunnerTest::doNothing;

	private static final BatchAttempt ATTEMPT = new BatchAttempt(BatchJob.RISK_CALC, LocalDate.of(2026, 12, 4),
		LocalDateTime.of(2026, 12, 4, 23, 30));

	private final MutableClock clock = new MutableClock(NOW);
	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final TaskScheduler scheduler = mock(TaskScheduler.class);
	private final ScheduledFuture<?> heartbeat = mock(ScheduledFuture.class);
	private ExecutorService executor;
	private BatchRunner runner;

	@BeforeEach
	void setUp() {
		executor = Executors.newSingleThreadExecutor();
		doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), any(Instant.class),
			any(Duration.class));
		when(logService.start(BatchJob.RISK_CALC, BASE_DATE)).thenReturn(ATTEMPT);
		runner = new BatchRunner(executor, scheduler, logService, clock);
	}

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
	}

	@Test
	@DisplayName("잠금을 가진 실행이 있으면 두 번째 실행 요청은 시작되지 않고 실행 중 정보를 받는다")
	void secondRequestGetsRunningInfo() throws InterruptedException {
		CountDownLatch release = new CountDownLatch(1);
		AtomicInteger secondRuns = new AtomicInteger();

		BatchStartResult first = runner.start(BatchJob.DAILY_PUBLISH, BASE_DATE, context -> await(release));
		clock.advance(Duration.ofMinutes(3));
		BatchStartResult second = runner.start(BatchJob.INITIAL_LOAD, BASE_DATE,
			context -> secondRuns.incrementAndGet());

		assertThat(first).isEqualTo(new Started(new BatchRun(BatchJob.DAILY_PUBLISH, BASE_DATE, NOW)));
		assertThat(second).isEqualTo(new AlreadyRunning(new BatchRun(BatchJob.DAILY_PUBLISH, BASE_DATE, NOW)));
		release.countDown();
		awaitIdle();
		assertThat(secondRuns).hasValue(0);
	}

	@Test
	@DisplayName("여러 요청이 한꺼번에 와도 한 실행만 시작된다")
	void concurrentRequestsStartOnlyOne() throws InterruptedException {
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch ready = new CountDownLatch(1);
		ExecutorService callers = Executors.newFixedThreadPool(8);
		List<BatchStartResult> results = new ArrayList<>();
		try {
			List<java.util.concurrent.Future<BatchStartResult>> futures = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				futures.add(callers.submit(() -> {
					ready.await();
					return runner.start(BatchJob.KRX_DAILY, BASE_DATE, context -> await(release));
				}));
			}
			ready.countDown();
			for (var future : futures) {
				results.add(future.get(5, TimeUnit.SECONDS));
			}
		} catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
			throw new AssertionError(e);
		} finally {
			release.countDown();
			callers.shutdownNow();
		}

		assertThat(results).filteredOn(Started.class::isInstance).hasSize(1);
		assertThat(results).filteredOn(AlreadyRunning.class::isInstance).hasSize(7);
	}

	@Test
	@DisplayName("작업이 끝나면 잠금이 풀려 다음 실행이 시작된다")
	void releasesLockAfterSuccess() throws InterruptedException {
		runner.start(BatchJob.KRX_DAILY, BASE_DATE, NO_WORK);
		awaitIdle();

		assertThat(runner.start(BatchJob.KRX_DAILY, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
	}

	@Test
	@DisplayName("작업이 예외로 끝나도 잠금이 풀려 다음 실행이 시작되고, 이 실행이 끝내지 못한 이력은 FAILED와 사유로 남는다")
	void releasesLockAfterException() throws InterruptedException {
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			context.start(BatchJob.RISK_CALC, BASE_DATE);
			throw new IllegalStateException("계산 오류");
		});
		awaitIdle();

		assertThat(runner.start(BatchJob.RISK_CALC, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
		verify(logService).fail(ATTEMPT, "작업 예외로 중단: IllegalStateException: 계산 오류");
	}

	@Test
	@DisplayName("메시지 없는 예외는 사유에 예외 이름만 남긴다")
	void reasonWithoutMessage() throws InterruptedException {
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			context.start(BatchJob.RISK_CALC, BASE_DATE);
			throw new IllegalStateException();
		});
		awaitIdle();

		verify(logService).fail(ATTEMPT, "작업 예외로 중단: IllegalStateException");
	}

	@Test
	@DisplayName("작업이 Error로 끝나도 잠금이 풀리고 남은 RUNNING 이력은 FAILED로 남는다")
	void releasesLockAfterError() throws InterruptedException {
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			context.start(BatchJob.RISK_CALC, BASE_DATE);
			throw new StackOverflowError();
		});
		awaitIdle();

		assertThat(runner.start(BatchJob.RISK_CALC, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
		verify(logService).fail(ATTEMPT, "작업 예외로 중단: StackOverflowError");
	}

	@Test
	@DisplayName("예외 사유를 기록하다 실패해도 잠금은 풀린다")
	void releasesLockEvenWhenRecordingFails() throws InterruptedException {
		doThrow(new IllegalStateException("DB 오류")).when(logService).fail(any(), anyString());
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			context.start(BatchJob.RISK_CALC, BASE_DATE);
			throw new IllegalStateException("계산 오류");
		});
		awaitIdle();

		assertThat(runner.start(BatchJob.RISK_CALC, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
	}

	@Test
	@DisplayName("실행 중에는 1분마다 이 실행이 연 이력의 heartbeat만 갱신하고, 실행이 끝나면 멈춘다")
	void heartbeatEveryMinuteWhileRunning() throws InterruptedException {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch finish = new CountDownLatch(1);
		CountDownLatch finished = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			BatchAttempt attempt = context.start(BatchJob.RISK_CALC, BASE_DATE);
			started.countDown();
			await(finish);
			context.finish(attempt, BatchResult.success(1, 1, 0));
			finished.countDown();
			await(release);
		});

		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler, timeout(1000)).scheduleAtFixedRate(task.capture(), eq(NOW.plus(Duration.ofMinutes(1))),
			eq(Duration.ofMinutes(1)));
		assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
		task.getValue().run();
		verify(logService).touchHeartbeat(List.of(ATTEMPT));

		finish.countDown();
		assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
		task.getValue().run();
		verify(logService).touchHeartbeat(List.of());
		verify(heartbeat, never()).cancel(anyBoolean());

		release.countDown();
		awaitIdle();
		verify(heartbeat).cancel(false);
	}

	@Test
	@DisplayName("여러 이력을 연 실행이 예외로 끝나면 한 이력의 실패 기록이 실패해도 나머지 이력을 끝까지 기록하고 잠금을 푼다")
	void recordsEveryOpenAttemptEvenIfOneFails() throws InterruptedException {
		BatchAttempt parent = new BatchAttempt(BatchJob.INITIAL_LOAD, BASE_DATE, LocalDateTime.of(2026, 12, 4, 23, 30));
		BatchAttempt child = new BatchAttempt(BatchJob.KRX_BACKFILL, BASE_DATE, LocalDateTime.of(2026, 12, 4, 23, 31));
		when(logService.start(BatchJob.INITIAL_LOAD, BASE_DATE)).thenReturn(parent);
		when(logService.start(BatchJob.KRX_BACKFILL, BASE_DATE)).thenReturn(child);
		doThrow(new IllegalStateException("DB 오류")).when(logService).fail(eq(parent), anyString());
		doThrow(new IllegalStateException("DB 오류")).when(logService).fail(eq(child), anyString());
		BatchAttempt third = new BatchAttempt(BatchJob.RISK_CALC, BASE_DATE, LocalDateTime.of(2026, 12, 4, 23, 30));

		runner.start(BatchJob.INITIAL_LOAD, BASE_DATE, context -> {
			context.start(BatchJob.INITIAL_LOAD, BASE_DATE);
			context.start(BatchJob.KRX_BACKFILL, BASE_DATE);
			context.start(BatchJob.RISK_CALC, BASE_DATE);
			throw new IllegalStateException("적재 오류");
		});
		awaitIdle();

		String reason = "작업 예외로 중단: IllegalStateException: 적재 오류";
		verify(logService).fail(parent, reason);
		verify(logService).fail(child, reason);
		verify(logService).fail(third, reason);
		assertThat(runner.start(BatchJob.KRX_DAILY, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
	}

	@Test
	@DisplayName("예외로 끝나도 이 실행이 이미 끝낸 이력은 FAILED로 바꾸지 않는다")
	void exceptionDoesNotTouchFinishedAttempts() throws InterruptedException {
		runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> {
			BatchAttempt attempt = context.start(BatchJob.RISK_CALC, BASE_DATE);
			context.finish(attempt, BatchResult.success(1, 1, 0));
			throw new IllegalStateException("후속 처리 오류");
		});
		awaitIdle();

		verify(logService, never()).fail(any(), anyString());
	}

	@Test
	@DisplayName("실행기가 작업을 받지 못하면 잠금을 풀고 예외를 그대로 던져, 같은 실행 잠금으로 다음 실행이 시작된다")
	void releasesLockWhenExecutorRejects() {
		AtomicInteger submissions = new AtomicInteger();
		BatchRunner rejectingOnce = new BatchRunner(work -> {
			if (submissions.getAndIncrement() == 0) {
				throw new RejectedExecutionException("가득 참");
			}
			work.run();
		}, scheduler, logService, clock);

		assertThatThrownBy(() -> rejectingOnce.start(BatchJob.KRX_DAILY, BASE_DATE, NO_WORK))
			.isInstanceOf(RejectedExecutionException.class);
		assertThat(rejectingOnce.start(BatchJob.KRX_DAILY, BASE_DATE, NO_WORK)).isInstanceOf(Started.class);
	}

	/** 단일 스레드 실행기에 빈 작업을 넣고 기다려, 앞선 작업이 끝났음을 확인한다 */
	private void awaitIdle() throws InterruptedException {
		CountDownLatch done = new CountDownLatch(1);
		executor.execute(done::countDown);
		assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
	}

	private static void doNothing(BatchRunContext context) {
		// 잠금만 확인하는 작업이다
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

	@Test
	@DisplayName("실행 중에는 잠금을 가진 실행을, 끝나면 빈 값을 돌려준다")
	void runningReportsLockHolder() throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		Started started = (Started)runner.start(BatchJob.RISK_CALC, BASE_DATE, context -> await(release));

		assertThat(runner.running()).contains(started.run());
		release.countDown();
		executor.shutdown();
		assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
		assertThat(runner.running()).isEmpty();
	}
}
