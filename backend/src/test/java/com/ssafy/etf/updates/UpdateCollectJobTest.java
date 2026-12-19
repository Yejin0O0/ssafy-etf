package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.DayOfWeek;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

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
	@DisplayName("한국 시각 월요일 06:30에 기업 연결표를 동기화하고, 매일 07:00·12:00에 공시를, 18:00에 공시와 기준금리를 수집한다")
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
