package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 인증 정리 작업을 {@code etf.batch.enabled}로 켜고 끈다 (BE 컨벤션 9절, Issue #138).
 */
class LoginTokenCleanupJobTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withBean(LoginTokenService.class, () -> mock(LoginTokenService.class))
		.withBean(LoginService.class, () -> mock(LoginService.class))
		.withBean(EmailVerificationService.class, () -> mock(EmailVerificationService.class))
		.withBean(PasswordResetService.class, () -> mock(PasswordResetService.class))
		.withUserConfiguration(LoginTokenCleanupJob.class);

	@Test
	@DisplayName("etf.batch.enabled가 false면 정리 작업이 등록되지 않는다")
	void notRegisteredWhenBatchDisabled() {
		contextRunner.withPropertyValues("etf.batch.enabled=false")
			.run(context -> assertThat(context).doesNotHaveBean(LoginTokenCleanupJob.class));
	}

	@Test
	@DisplayName("설정이 없으면 정리 작업이 등록된다")
	void registeredWhenBatchSettingMissing() {
		contextRunner.run(context -> assertThat(context).hasSingleBean(LoginTokenCleanupJob.class));
	}

	@ParameterizedTest(name = "{0}은 매일 {1}에 돈다")
	@CsvSource({
		"run, 0 0 4 * * *",
		"cleanUpLoginFailures, 0 10 4 * * *",
		"cleanUpEmailVerifications, 0 20 4 * * *",
		"cleanUpPasswordResetTokens, 0 30 4 * * *"
	})
	@DisplayName("정리 작업 4개의 실행 시각은 그대로다")
	void scheduleUnchanged(String methodName, String cron) throws NoSuchMethodException {
		Scheduled scheduled = LoginTokenCleanupJob.class.getMethod(methodName).getAnnotation(Scheduled.class);

		assertThat(scheduled.cron()).isEqualTo(cron);
		assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
	}

	@Test
	@DisplayName("정리 작업 4개는 각자 맡은 Service의 정리만 부른다")
	void eachJobCallsItsOwnCleanUp() {
		LoginTokenService loginTokenService = mock(LoginTokenService.class);
		LoginService loginService = mock(LoginService.class);
		EmailVerificationService emailVerificationService = mock(EmailVerificationService.class);
		PasswordResetService passwordResetService = mock(PasswordResetService.class);
		LoginTokenCleanupJob job = new LoginTokenCleanupJob(loginTokenService, loginService,
			emailVerificationService, passwordResetService);

		job.run();
		verify(loginTokenService).cleanUp();
		verifyNoInteractions(loginService, emailVerificationService, passwordResetService);

		job.cleanUpLoginFailures();
		verify(loginService).cleanUp();
		verifyNoInteractions(emailVerificationService, passwordResetService);

		job.cleanUpEmailVerifications();
		verify(emailVerificationService).cleanUp();
		verifyNoInteractions(passwordResetService);

		job.cleanUpPasswordResetTokens();
		verify(passwordResetService).cleanUp();
		verifyNoMoreInteractions(loginTokenService, loginService, emailVerificationService, passwordResetService);
	}
}
