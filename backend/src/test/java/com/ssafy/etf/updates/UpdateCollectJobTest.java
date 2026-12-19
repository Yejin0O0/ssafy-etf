package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import com.ssafy.etf.datacollect.BatchJob;
import com.ssafy.etf.datacollect.BatchRun;
import com.ssafy.etf.datacollect.BatchStartResult;

/**
 * ETF 소식 자동 실행 (data-pipeline.md 'ETF 소식 수집' 작업 표, Issue #346). 날짜는 가짜 값이다.
 */
class UpdateCollectJobTest {

	private final UpdateBatchService batchService = mock(UpdateBatchService.class);

	@Test
	@DisplayName("etf.batch.enabled가 false면(dummy 프로필) 소식 자동 실행이 등록되지 않는다")
	void notRegisteredWhenBatchDisabled() {
		contextRunner().withPropertyValues("etf.batch.enabled=false")
			.run(context -> assertThat(context).doesNotHaveBean(UpdateCollectJob.class));
		contextRunner().withPropertyValues("etf.batch.enabled=true")
			.run(context -> assertThat(context).hasSingleBean(UpdateCollectJob.class));
		verifyNoInteractions(batchService);
	}

	@Test
	@DisplayName("한국 시각 월요일 06:30에 기업 연결표를 동기화하고, 매일 07:00·12:00에 공시를, 18:00에 공시와 기준금리를 수집하고, 매일 03:00에 보관 정리를 한다")
	void schedules() throws NoSuchMethodException {
		Scheduled sync = UpdateCollectJob.class.getMethod("syncCompanies").getAnnotation(Scheduled.class);
		Scheduled collect = UpdateCollectJob.class.getMethod("collectDisclosures").getAnnotation(Scheduled.class);
		Scheduled evening = UpdateCollectJob.class.getMethod("collectEvening").getAnnotation(Scheduled.class);
		assertThat(sync.zone()).isEqualTo("Asia/Seoul");
		assertThat(collect.zone()).isEqualTo("Asia/Seoul");
		assertThat(evening.zone()).isEqualTo("Asia/Seoul");

		LocalDateTime syncNext = CronExpression.parse(sync.cron()).next(LocalDateTime.of(2097, 3, 12, 0, 0));
		assertThat(syncNext.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
		assertThat(syncNext.toLocalTime()).hasToString("06:30");
		CronExpression cron = CronExpression.parse(collect.cron());
		LocalDateTime first = cron.next(LocalDateTime.of(2097, 3, 16, 0, 0));
		LocalDateTime second = cron.next(first);
		LocalDateTime third = cron.next(second);
		assertThat(first.getHour()).isEqualTo(7);
		assertThat(second.getHour()).isEqualTo(12);
		assertThat(third.getHour()).isEqualTo(7);
		LocalDateTime eveningNext = CronExpression.parse(evening.cron()).next(LocalDateTime.of(2097, 3, 16, 0, 0));
		assertThat(eveningNext.toLocalTime()).hasToString("18:00");
		assertThat(CronExpression.parse(evening.cron()).next(eveningNext).toLocalTime()).hasToString("18:00");
		Scheduled cleanup = UpdateCollectJob.class.getMethod("cleanupExpired").getAnnotation(Scheduled.class);
		assertThat(cleanup.zone()).isEqualTo("Asia/Seoul");
		assertThat(CronExpression.parse(cleanup.cron()).next(LocalDateTime.of(2097, 3, 16, 0, 0)))
			.isEqualTo(LocalDateTime.of(2097, 3, 16, 3, 0));
	}

	@Test
	@DisplayName("03:00 보관 정리가 다른 소식 작업 잠금에 걸리면 04:00~06:00 매시 다시 시도하고, 시작하면 그날은 더 시도하지 않는다")
	void retriesCleanupWhenLocked() throws NoSuchMethodException {
		Scheduled retry = UpdateCollectJob.class.getMethod("retryCleanup").getAnnotation(Scheduled.class);
		CronExpression cron = CronExpression.parse(retry.cron());
		LocalDateTime first = cron.next(LocalDateTime.of(2097, 3, 16, 3, 0));
		assertThat(first).isEqualTo(LocalDateTime.of(2097, 3, 16, 4, 0));
		assertThat(cron.next(cron.next(first))).isEqualTo(LocalDateTime.of(2097, 3, 16, 6, 0));
		assertThat(cron.next(LocalDateTime.of(2097, 3, 16, 6, 0)).toLocalDate()).isEqualTo("2097-03-17");

		BatchRun running = new BatchRun(BatchJob.DART_COLLECT, null, Instant.EPOCH);
		BatchRun started = new BatchRun(BatchJob.UPDATE_CLEANUP, null, Instant.EPOCH);
		given(batchService.startCleanup()).willReturn(new BatchStartResult.AlreadyRunning(running),
			new BatchStartResult.Started(started));
		UpdateCollectJob job = new UpdateCollectJob(batchService, new DefaultApplicationArguments());

		job.retryCleanup();
		job.cleanupExpired();
		job.retryCleanup();
		job.retryCleanup();

		then(batchService).should(times(2)).startCleanup();
	}

	@Test
	@DisplayName("초기 적재 명령으로 켠 프로세스에서는 돌지 않는다")
	void skipsInInitialLoadProcess() {
		UpdateCollectJob job = new UpdateCollectJob(batchService,
			new DefaultApplicationArguments("--batch.initial-load=true"));

		job.syncCompanies();
		job.collectDisclosures();
		job.collectEvening();

		verifyNoInteractions(batchService);
	}

	private ApplicationContextRunner contextRunner() {
		return new ApplicationContextRunner().withBean(UpdateBatchService.class, () -> batchService)
			.withBean(ApplicationArguments.class, DefaultApplicationArguments::new)
			.withUserConfiguration(UpdateCollectJob.class);
	}
}
