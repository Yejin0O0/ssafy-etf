package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 지표 이벤트 정리 작업을 {@code etf.batch.enabled}로 켜고 끈다 (BE 컨벤션 9절, Issue #166).
 */
class RiskProfileEventCleanupJobTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withBean(RiskProfileEventService.class, () -> mock(RiskProfileEventService.class))
		.withUserConfiguration(RiskProfileEventCleanupJob.class);

	@Test
	@DisplayName("etf.batch.enabled가 false면 정리 작업이 등록되지 않는다")
	void notRegisteredWhenBatchDisabled() {
		contextRunner.withPropertyValues("etf.batch.enabled=false")
			.run(context -> assertThat(context).doesNotHaveBean(RiskProfileEventCleanupJob.class));
	}

	@Test
	@DisplayName("설정이 없으면 정리 작업이 등록되고, 실행하면 이벤트를 정리한다")
	void registeredWhenBatchSettingMissing() {
		contextRunner.run(context -> {
			assertThat(context).hasSingleBean(RiskProfileEventCleanupJob.class);
			context.getBean(RiskProfileEventCleanupJob.class).run();
			verify(context.getBean(RiskProfileEventService.class)).cleanUpEvents();
		});
	}
}
