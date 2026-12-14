package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;

/**
 * 배포 전 초기 적재 명령 (data-pipeline.md 초기 적재, Issue #225). 공통 실행 잠금은 실제 스레드로 돌리고 적재 서비스는 가짜다.
 */
class InitialLoadCommandTest {

	/** 실행 시각: 2099-03-12(목) 10:00 한국 시각. 목표 거래일 T₀는 3월 11일(수)이다 */
	private static final Instant NOW = Instant.parse("2099-03-12T01:00:00Z");
	private static final LocalDate T0 = LocalDate.of(2099, 3, 11);
	private static final DefaultApplicationArguments ARGS = new DefaultApplicationArguments(
		"--batch.initial-load=true");

	private final InitialLoadService loadService = mock(InitialLoadService.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);
	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
	private ExecutorService executor;
	private BatchRunner runner;
	private InitialLoadCommand command;

	@BeforeEach
	void setUp() {
		executor = Executors.newSingleThreadExecutor();
		runner = new BatchRunner(executor, mock(TaskScheduler.class), logService, clock);
		when(calendarService.calendar()).thenReturn(new TradingCalendar(Set.of()));
		command = new InitialLoadCommand(runner, loadService, calendarService, clock, Duration.ofMillis(10));
	}

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
	}

	@Test
	@DisplayName("실행일의 직전 거래일을 T₀로 잡아 공통 실행 잠금으로 적재하고, 끝날 때까지 기다려 SUCCESS면 종료 코드 0이다")
	void loadsWithLockAndExitsZeroOnSuccess() throws Exception {
		when(loadService.load(any(), eq(T0))).thenReturn(BatchStatus.SUCCESS);

		command.run(ARGS);

		verify(loadService).load(any(BatchRunContext.class), eq(T0));
		assertThat(command.getExitCode()).isZero();
	}

	@Test
	@DisplayName("적재가 FAILED로 끝나면 종료 코드가 0이 아니다")
	void exitsNonZeroOnFailure() throws Exception {
		when(loadService.load(any(), eq(T0))).thenReturn(BatchStatus.FAILED);

		command.run(ARGS);

		assertThat(command.getExitCode()).isNotZero();
	}

	@Test
	@DisplayName("적재가 예외로 끝나도 기다림이 풀리고 종료 코드가 0이 아니다")
	void exitsNonZeroOnException() throws Exception {
		when(loadService.load(any(), eq(T0))).thenThrow(new IllegalStateException("가짜 DB 오류"));

		command.run(ARGS);

		assertThat(command.getExitCode()).isNotZero();
	}

	@Test
	@DisplayName("적재가 예외로 끝나면 열린 이력을 FAILED로 남긴 뒤에 명령이 끝난다")
	void recordsFailureBeforeExiting() {
		BatchAttempt attempt = new BatchAttempt(BatchJob.INITIAL_LOAD, InitialLoadService.startDate(T0),
			LocalDateTime.of(2099, 3, 12, 10, 0));
		when(logService.start(BatchJob.INITIAL_LOAD, attempt.baseDate())).thenReturn(attempt);
		when(loadService.load(any(), eq(T0))).thenAnswer(invocation -> {
			BatchRunContext context = invocation.getArgument(0);
			context.start(BatchJob.INITIAL_LOAD, attempt.baseDate());
			throw new IllegalStateException("가짜 DB 오류");
		});
		// 실패 기록이 늦게 끝나도 명령은 그 기록을 기다린다
		java.util.concurrent.atomic.AtomicBoolean recorded = new java.util.concurrent.atomic.AtomicBoolean();
		doAnswer(invocation -> {
			Thread.sleep(200);
			recorded.set(true);
			return null;
		}).when(logService).fail(eq(attempt), anyString());

		command.run(ARGS);

		assertThat(recorded).isTrue();
		assertThat(command.getExitCode()).isNotZero();
	}

	@Test
	@DisplayName("다른 배치가 실행 중이면 적재하지 않고 종료 코드가 0이 아니다")
	void exitsNonZeroWhenAlreadyRunning() throws Exception {
		BatchRunner busy = mock(BatchRunner.class);
		when(busy.start(any(), any(), any())).thenReturn(new BatchStartResult.AlreadyRunning(
			new BatchRun(BatchJob.KRX_DAILY, T0, NOW)));
		InitialLoadCommand blocked = new InitialLoadCommand(busy, loadService, calendarService, clock);

		blocked.run(ARGS);

		verifyNoInteractions(loadService);
		assertThat(blocked.getExitCode()).isNotZero();
	}

	@Test
	@DisplayName("명령 인자에 적재 옵션이 있을 때만 적재 명령으로 본다(웹 서버 없이 켜고 끝나면 종료한다)")
	void requestedOnlyWithOption() {
		assertThat(InitialLoadCommand.isRequested(new String[] {"--batch.initial-load=true"})).isTrue();
		assertThat(InitialLoadCommand.isRequested(new String[] {})).isFalse();
		assertThat(InitialLoadCommand.isRequested(new String[] {"--batch.initial-load=false"})).isFalse();
		assertThat(InitialLoadCommand.isRequested(new String[] {"--spring.profiles.active=local"})).isFalse();
	}

	@Test
	@DisplayName("서버 시작 옵션 없이 켜면 초기 적재 명령이 만들어지지 않는다")
	void notCreatedWithoutOption() {
		ApplicationContextRunner context = new ApplicationContextRunner()
			.withBean(BatchRunner.class, () -> runner)
			.withBean(InitialLoadService.class, () -> loadService)
			.withBean(TradingCalendarService.class, () -> calendarService)
			.withBean(Clock.class, () -> clock)
			.withUserConfiguration(InitialLoadCommand.class);

		context.run(started -> assertThat(started).doesNotHaveBean(InitialLoadCommand.class));
		context.withPropertyValues("batch.initial-load=true")
			.run(started -> assertThat(started).hasSingleBean(InitialLoadCommand.class));
	}

	@Test
	@DisplayName("옵션이 명령 인자가 아니라 .env·환경변수로 들어와 명령이 만들어져도 적재하지 않는다(웹 서버 시작을 막지 않는다)")
	void ignoresOptionOutsideCommandLine() {
		command.run(new DefaultApplicationArguments());

		verifyNoInteractions(loadService);
	}

	@Test
	@DisplayName("적재가 Error로 끝나도 기다림이 풀리고 종료 코드가 0이 아니다")
	void exitsNonZeroOnError() {
		when(loadService.load(any(), eq(T0))).thenThrow(new StackOverflowError("가짜 오류"));

		assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> command.run(ARGS));

		assertThat(command.getExitCode()).isNotZero();
	}

	@Test
	@DisplayName("잠금은 얻었지만 적재 작업이 불리기 전에 실행이 끝나도(예: heartbeat 등록 실패) 기다림이 풀리고 종료 코드가 0이 아니다")
	void exitsNonZeroWhenWorkNeverStarts() {
		BatchRunner released = mock(BatchRunner.class);
		BatchRun run = new BatchRun(BatchJob.INITIAL_LOAD, InitialLoadService.startDate(T0), NOW);
		when(released.start(any(), any(), any())).thenReturn(new BatchStartResult.Started(run));
		when(released.running()).thenReturn(java.util.Optional.empty());
		InitialLoadCommand stuck = new InitialLoadCommand(released, loadService, calendarService, clock,
			Duration.ofMillis(10));

		assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> stuck.run(ARGS));

		verifyNoInteractions(loadService);
		assertThat(stuck.getExitCode()).isNotZero();
	}
}
