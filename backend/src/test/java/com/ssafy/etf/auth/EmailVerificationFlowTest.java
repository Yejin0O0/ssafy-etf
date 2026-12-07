package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Assumptions.*;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 이메일 인증 코드 발송·확인과 인증 증표를 실제 테이블로 확인한다 (MVP-A01, Issue #19).
 */
@DbTest
@Import({EmailVerificationService.class, EmailVerificationFlowTest.Config.class})
class EmailVerificationFlowTest {

	private static final Instant START = Instant.parse("2026-12-08T00:00:00Z");
	private static final String EMAIL = "user@example.com";

	@Autowired
	private EmailVerificationService service;
	@Autowired
	private FakeAuthMailSender mailSender;
	@Autowired
	private MutableClock clock;

	@BeforeEach
	void setUp() {
		mailSender.sent().clear();
		mailSender.failNext(false);
	}

	@Test
	@DisplayName("인증 코드는 6자리 숫자로 정규화한 이메일에 보낸다")
	void sendsSixDigitCode() {
		service.send(" User@Example.com ");

		assertThat(mailSender.sent()).singleElement().satisfies(sent -> {
			assertThat(sent.to()).isEqualTo(EMAIL);
			assertThat(sent.code()).matches("\\d{6}");
		});
	}

	@Test
	@DisplayName("10분 안에는 코드가 맞고, 10분이 지나면 AUTH_VERIFICATION_CODE_EXPIRED다")
	void expiresCodeAfterTenMinutes() {
		service.send(EMAIL);
		String code = mailSender.lastCode();
		clock.advance(Duration.ofMinutes(10).minusSeconds(1));

		assertThat(service.confirm(EMAIL, code)).isNotBlank();

		service.send("late@example.com");
		String lateCode = mailSender.lastCode();
		clock.advance(Duration.ofMinutes(10));

		assertThat(confirmFails("late@example.com", lateCode).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED);
	}

	@Test
	@DisplayName("1분 안에 다시 보내면 TOO_MANY_REQUESTS와 남은 초를 주고 메일은 가지 않는다")
	void rejectsResendWithinOneMinute() {
		service.send(EMAIL);
		clock.advance(Duration.ofSeconds(59));

		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> service.send(EMAIL));

		assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.TOO_MANY_REQUESTS);
		assertThat(ex.getProperties()).containsEntry(BusinessException.RETRY_AFTER_SECONDS, 1L);
		assertThat(mailSender.sent()).hasSize(1);
	}

	@Test
	@DisplayName("1분이 지나면 새 코드를 보내고, 이전 코드는 410이고 새 코드는 맞다")
	void resendInvalidatesPreviousCode() {
		service.send(EMAIL);
		String oldCode = mailSender.lastCode();
		clock.advance(Duration.ofMinutes(1));

		service.send(EMAIL);
		String newCode = mailSender.lastCode();

		assertThat(mailSender.sent()).hasSize(2);
		assumeThat(newCode).isNotEqualTo(oldCode);
		assertThat(confirmFails(EMAIL, oldCode).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED);
		assertThat(service.confirm(EMAIL, newCode)).isNotBlank();
	}

	private BusinessException confirmFails(String email, String code) {
		return catchThrowableOfType(BusinessException.class, () -> service.confirm(email, code));
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}

		@Bean
		FakeAuthMailSender mailSender() {
			return new FakeAuthMailSender();
		}
	}
}
