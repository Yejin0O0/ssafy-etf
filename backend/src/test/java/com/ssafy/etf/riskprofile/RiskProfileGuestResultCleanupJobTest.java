package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 비회원 임시 결과 정리 작업을 {@code etf.batch.enabled}로 켜고 끈다 (BE 컨벤션 9절, Issue #126).
 */
class RiskProfileGuestResultCleanupJobTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withBean(RiskProfileResultService.class, () -> mock(RiskProfileResultService.class))
		.withUserConfiguration(RiskProfileGuestResultCleanupJob.class);

	@Test
	@DisplayName("etf.batch.enabled가 false면 정리 작업이 등록되지 않는다")
	void notRegisteredWhenBatchDisabled() {
		contextRunner.withPropertyValues("etf.batch.enabled=false")
			.run(context -> assertThat(context).doesNotHaveBean(RiskProfileGuestResultCleanupJob.class));
	}

	@Test
	@DisplayName("설정이 없으면 정리 작업이 등록된다")
	void registeredWhenBatchSettingMissing() {
		contextRunner.run(context -> assertThat(context).hasSingleBean(RiskProfileGuestResultCleanupJob.class));
	}
}
