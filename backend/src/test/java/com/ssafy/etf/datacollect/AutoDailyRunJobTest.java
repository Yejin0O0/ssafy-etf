package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

/**
 * 배치 자동 실행 (data-pipeline.md 실행 방식과 일상 수집·재시도·시간대, Issue #268). 날짜(2097년)는 가짜 값이다. 2097-03-11은 월요일이다.
 */
@ExtendWith(OutputCaptureExtension.class)
class AutoDailyRunJobTest {

	private static final LocalDate MONDAY = LocalDate.of(2097, 3, 11);
	/** 월요일의 목표 거래일(직전 금요일) */
	private static final LocalDate FRIDAY = LocalDate.of(2097, 3, 8);
	private static final BatchRun RUNNING = new BatchRun(BatchJob.DAILY_PUBLISH, FRIDAY, Instant.EPOCH);

	private final BatchRunner runner = mock(BatchRunner.class);
	private final DailyRunService dailyRunService = mock(DailyRunService.class);
	private final AutoRunPlanner planner = mock(AutoRunPlanner.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);
	private final BatchRunContext context = new BatchRunContext(mock(BatchRunLogService.class));

	@BeforeEach
	void setUp() {
		given(calendarService.calendar()).willReturn(new TradingCalendar(List.of()));
		given(runner.start(any(), any(), any())).willReturn(new BatchStartResult.Started(RUNNING));
	}

	@Test
	@DisplayName("etf.batch.enabled가 false면 자동 실행이 등록되지 않는다")
	void notRegisteredWhenBatchDisabled() {
		contextRunner().withPropertyValues("etf.batch.enabled=false")
			.run(context -> assertThat(context).doesNotHaveBean(AutoDailyRunJob.class));
	}

	@Test
	@DisplayName("서버를 켜기만 하면 자동 실행이 등록돼도 수집을 시작하지 않는다")
	void startupDoesNotCollect() {
		contextRunner().withPropertyValues("etf.batch.enabled=true")
			.run(context -> assertThat(context).hasSingleBean(AutoDailyRunJob.class));

		verifyNoInteractions(runner, dailyRunService, planner);
	}

	@Test
	@DisplayName("한국 시각 평일 08:30부터 1시간 간격으로 돌고, 12:30이 마지막이다")
	void scheduledFromEightThirtyToTwelveThirtyOnWeekdays() throws NoSuchMethodException {
		Scheduled scheduled = AutoDailyRunJob.class.getMethod("run").getAnnotation(Scheduled.class);
		assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");

		CronExpression cron = CronExpression.parse(scheduled.cron());
		List<LocalDateTime> fires = new ArrayList<>();
		LocalDateTime time = LocalDateTime.of(2097, 3, 14, 0, 0); // 목요일
		for (int i = 0; i < 11; i++) {
			time = cron.next(time);
			fires.add(time);
		}

		// 금요일 12:30 다음은 주말을 건너뛴 월요일 08:30이다
		assertThat(fires).containsExactly(at(14, 8), at(14, 9), at(14, 10), at(14, 11), at(14, 12), at(15, 8),
			at(15, 9), at(15, 10), at(15, 11), at(15, 12), at(18, 8));
	}

	@Test
	@DisplayName("거래일 08:30에 직전 거래일을 목표로 일상 수집을 시작하고, 공개 뒤 임베딩까지 같은 흐름이 돈다")
	void startsDailyRunOnTradingDay() {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.COLLECT);

		job(MONDAY, 8).run();

		work(BatchJob.DAILY_PUBLISH).run(context);
		verify(dailyRunService).run(context, FRIDAY);
		verify(dailyRunService, never()).runEmbedding(any(), any());
	}

	@Test
	@DisplayName("휴장일에는 시작하지 않는다")
	void skipsMarketHoliday() {
		given(calendarService.calendar()).willReturn(new TradingCalendar(List.of(MONDAY)));

		job(MONDAY, 8).run();

		verifyNoInteractions(runner, planner);
	}

	@Test
	@DisplayName("주말에는 시작하지 않는다")
	void skipsWeekend() {
		job(MONDAY.minusDays(1), 8).run();

		verifyNoInteractions(runner, planner);
	}

	@Test
	@DisplayName("공개가 끝나고 임베딩만 남았으면 KRX·ETFro 없이 임베딩만 돈다")
	void runsEmbeddingOnly() {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.EMBEDDING_ONLY);

		job(MONDAY, 10).run();

		work(BatchJob.DAILY_PUBLISH).run(context);
		verify(dailyRunService).runEmbedding(context, FRIDAY);
		verify(dailyRunService, never()).run(any(), any());
	}

	@Test
	@DisplayName("잠금을 얻는 사이 다른 실행이 ③·④ 실패를 남겼으면 잠금 안에서 다시 판단해 시작하지 않는다")
	void replansAfterAcquiringLock() {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.COLLECT, AutoRunPlanner.Plan.SKIP);

		job(MONDAY, 9).run();

		work(BatchJob.DAILY_PUBLISH).run(context);
		verifyNoInteractions(dailyRunService);
	}

	@Test
	@DisplayName("잠금을 얻는 사이 공개가 끝났으면 잠금 안에서 다시 판단해 임베딩만 돈다")
	void followsPlanDecidedInsideLock() {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.COLLECT,
			AutoRunPlanner.Plan.EMBEDDING_ONLY);

		job(MONDAY, 9).run();

		work(BatchJob.DAILY_PUBLISH).run(context);
		verify(dailyRunService).runEmbedding(context, FRIDAY);
		verify(dailyRunService, never()).run(any(), any());
	}

	@Test
	@DisplayName("초기 적재 명령으로 켠 프로세스에서는 자동 실행을 하지 않는다")
	void skipsInInitialLoadProcess() {
		Instant now = ZonedDateTime.of(MONDAY.atTime(8, 30), TradingCalendar.KOREA).toInstant();
		AutoDailyRunJob job = new AutoDailyRunJob(runner, dailyRunService, planner, calendarService,
			Clock.fixed(now, ZoneOffset.UTC), new DefaultApplicationArguments("--batch.initial-load=true"));

		job.run();

		verifyNoInteractions(runner, planner, dailyRunService);
	}

	@Test
	@DisplayName("더 할 일이 없으면 잠금을 잡지 않는다")
	void doesNothingWhenSkipped(CapturedOutput output) {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.SKIP);

		job(MONDAY, 11).run();

		verifyNoInteractions(runner);
		assertThat(output).contains("자동 실행을 건너뛴다");
	}

	@Test
	@DisplayName("이전 실행이 진행 중이면 자동 실행을 건너뛴다")
	void skipsWhileAnotherRunHoldsLock(CapturedOutput output) {
		given(planner.plan(eq(FRIDAY), any())).willReturn(AutoRunPlanner.Plan.COLLECT);
		given(runner.start(any(), any(), any())).willReturn(new BatchStartResult.AlreadyRunning(RUNNING));

		job(MONDAY, 9).run();

		verifyNoInteractions(dailyRunService);
		assertThat(output).contains("다른 배치가 실행 중이라 자동 실행을 건너뛴다");
	}

	private ApplicationContextRunner contextRunner() {
		return new ApplicationContextRunner()
			.withBean(BatchRunner.class, () -> runner)
			.withBean(DailyRunService.class, () -> dailyRunService)
			.withBean(AutoRunPlanner.class, () -> planner)
			.withBean(TradingCalendarService.class, () -> calendarService)
			.withBean(Clock.class, Clock::systemUTC)
			.withBean(ApplicationArguments.class, DefaultApplicationArguments::new)
			.withUserConfiguration(AutoDailyRunJob.class);
	}

	/** 한국 날짜 {@code date}의 {@code hour}:30에 도는 자동 실행 */
	private AutoDailyRunJob job(LocalDate date, int hour) {
		Instant now = ZonedDateTime.of(date.atTime(hour, 30), TradingCalendar.KOREA).toInstant();
		return new AutoDailyRunJob(runner, dailyRunService, planner, calendarService,
			Clock.fixed(now, ZoneOffset.UTC), new DefaultApplicationArguments());
	}

	private BatchWork work(BatchJob job) {
		ArgumentCaptor<BatchWork> captor = ArgumentCaptor.forClass(BatchWork.class);
		verify(runner).start(eq(job), eq(FRIDAY), captor.capture());
		return captor.getValue();
	}

	private static LocalDateTime at(int day, int hour) {
		return LocalDateTime.of(2097, 3, day, hour, 30);
	}
}
