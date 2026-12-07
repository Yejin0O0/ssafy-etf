package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Assumptions.*;

import java.time.Duration;
import java.time.Instant;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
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
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private DataSource dataSource;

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

	@Test
	@DisplayName("4번 틀리는 동안 남은 횟수를 4, 3, 2, 1로 주고, 그 뒤 맞는 코드는 성공한다")
	void confirmsAfterFourWrongCodes() {
		service.send(EMAIL);
		String code = mailSender.lastCode();

		for (int remaining = 4; remaining >= 1; remaining--) {
			BusinessException ex = confirmFails(EMAIL, wrongCode(code));
			assertThat(ex.getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_MISMATCH);
			assertThat(ex.getProperties()).containsEntry(EmailVerificationService.REMAINING_ATTEMPTS, remaining);
		}

		assertThat(service.confirm(EMAIL, code)).isNotBlank();
	}

	@Test
	@DisplayName("5번째로 틀리면 410이고, 그 뒤에는 맞는 코드도 410이다")
	void expiresCodeAfterFiveWrongCodes() {
		service.send(EMAIL);
		String code = mailSender.lastCode();
		for (int i = 0; i < 4; i++) {
			confirmFails(EMAIL, wrongCode(code));
		}

		assertThat(confirmFails(EMAIL, wrongCode(code)).getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED);
		assertThat(confirmFails(EMAIL, code).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED);
	}

	@Test
	@DisplayName("다시 보내면 틀린 횟수를 0부터 센다")
	void countsFailuresPerCode() {
		service.send(EMAIL);
		for (int i = 0; i < 4; i++) {
			confirmFails(EMAIL, wrongCode(mailSender.lastCode()));
		}
		clock.advance(Duration.ofMinutes(1));
		service.send(EMAIL);

		assertThat(confirmFails(EMAIL, wrongCode(mailSender.lastCode())).getProperties())
			.containsEntry(EmailVerificationService.REMAINING_ATTEMPTS, 4);
	}

	@Test
	@DisplayName("이미 가입한 이메일은 대소문자만 달라도 MEMBER_EMAIL_DUPLICATED이고 메일이 가지 않는다")
	void rejectsRegisteredEmail() {
		NewMemberRow member = new NewMemberRow("투자자1", MemberRole.USER, "v1", START);
		memberMapper.insertMember(member);
		memberMapper.insertLocalAccount(member.getId(), EMAIL, "password-hash", START);

		BusinessException ex = catchThrowableOfType(BusinessException.class,
			() -> service.send(" User@EXAMPLE.com "));

		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_EMAIL_DUPLICATED);
		assertThat(mailSender.sent()).isEmpty();
	}

	@Test
	@DisplayName("이미 확인한 코드를 다시 보내면 410이고 증표를 다시 주지 않는다")
	void rejectsConfirmedCodeAgain() {
		service.send(EMAIL);
		String code = mailSender.lastCode();
		service.confirm(EMAIL, code);

		assertThat(confirmFails(EMAIL, code).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED);
	}

	@Test
	@DisplayName("인증 증표는 인증한 이메일을 돌려주고, 한 번 쓰면 AUTH_VERIFICATION_PROOF_EXPIRED다")
	void proofCanBeUsedOnce() {
		String proof = verify(" User@Example.com ");

		assertThat(service.useProof(proof)).isEqualTo(Email.of(EMAIL));
		assertThat(useProofFails(proof).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@DisplayName("인증 증표는 30분이 지나면 410이다")
	void expiresProofAfterThirtyMinutes() {
		String proof = verify(EMAIL);
		clock.advance(Duration.ofMinutes(30));

		assertThat(useProofFails(proof).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@DisplayName("없거나 비어 있는 증표는 410이다")
	void rejectsUnknownProof() {
		assertThat(useProofFails("not-a-proof").getErrorCode())
			.isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
		assertThat(useProofFails(null).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@DisplayName("코드를 새로 보내면 이전 증표로는 가입할 수 없다")
	void resendInvalidatesPreviousProof() {
		String proof = verify(EMAIL);
		clock.advance(Duration.ofMinutes(1));
		service.send(EMAIL);

		assertThat(useProofFails(proof).getErrorCode()).isEqualTo(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("메일을 보내지 못하면 EXTERNAL_SERVICE_ERROR이고 기록이 남지 않아 바로 다시 보낼 수 있다")
	void rollsBackWhenMailFails() {
		String email = "mail-fail@example.com";
		try {
			mailSender.failNext(true);
			BusinessException ex = catchThrowableOfType(BusinessException.class, () -> service.send(email));
			assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);

			mailSender.failNext(false);
			service.send(email);
			assertThat(mailSender.sent()).hasSize(1);
		} finally {
			new JdbcTemplate(dataSource).update("DELETE FROM email_verification WHERE email = ?", email);
		}
	}

	@Test
	@DisplayName("정리는 코드와 증표가 만료된 지 하루가 지난 행만 지운다")
	void cleansUpExpiredVerifications() {
		service.send("code-only@example.com");
		verify("with-proof@example.com");
		clock.advance(Duration.ofMinutes(10).plusDays(1));

		service.cleanUp();

		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		assertThat(jdbc.queryForList("SELECT email FROM email_verification WHERE email LIKE '%@example.com'",
			String.class)).containsExactly("with-proof@example.com");
	}

	/** 코드를 보내고 맞혀 인증 증표를 받는다 */
	private String verify(String email) {
		service.send(email);
		return service.confirm(email, mailSender.lastCode());
	}

	private BusinessException useProofFails(String proof) {
		return catchThrowableOfType(BusinessException.class, () -> service.useProof(proof));
	}

	/** 맞는 코드와 다른 6자리 코드 */
	private static String wrongCode(String code) {
		return code.equals("000000") ? "000001" : "000000";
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
