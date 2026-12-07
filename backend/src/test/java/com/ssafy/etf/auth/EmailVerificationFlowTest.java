package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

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
