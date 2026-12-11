package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.ssafy.etf.member.Email;

@ExtendWith(OutputCaptureExtension.class)
class SmtpAuthMailSenderTest {

	private final JavaMailSender javaMailSender = mock(JavaMailSender.class);
	private final SmtpAuthMailSender sender = new SmtpAuthMailSender(javaMailSender, "team@example.com");

	@Test
	@DisplayName("인증 코드를 본문에 담아 받는 사람에게 보낸다")
	void sendsCodeToRecipient() {
		sender.sendVerificationCode(Email.of("user@example.com"), "123456");

		ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
		then(javaMailSender).should().send(message.capture());
		assertThat(message.getValue().getTo()).containsExactly("user@example.com");
		assertThat(message.getValue().getFrom()).isEqualTo("team@example.com");
		assertThat(message.getValue().getText()).contains("123456");
	}

	@Test
	@DisplayName("비밀번호 재설정 링크를 본문에 담아 받는 사람에게 보낸다")
	void sendsResetLinkToRecipient() {
		sender.sendPasswordResetLink(Email.of("user@example.com"), "http://localhost:5173/password/reset?token=abc");

		ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
		then(javaMailSender).should().send(message.capture());
		assertThat(message.getValue().getTo()).containsExactly("user@example.com");
		assertThat(message.getValue().getText()).contains("http://localhost:5173/password/reset?token=abc");
	}

	@Test
	@DisplayName("SMTP가 실패하면 MailDeliveryException을 던진다")
	void wrapsSmtpFailure() {
		willThrow(new MailSendException("down")).given(javaMailSender).send(any(SimpleMailMessage.class));

		assertThatThrownBy(() -> sender.sendVerificationCode(Email.of("user@example.com"), "123456"))
			.isInstanceOf(MailDeliveryException.class);
	}

	@Test
	@DisplayName("SMTP 인증이 실패해도 MailDeliveryException을 던지고 원인을 잇는다")
	void wrapsSmtpAuthenticationFailure() {
		MailAuthenticationException cause = new MailAuthenticationException("535");
		willThrow(cause).given(javaMailSender).send(any(SimpleMailMessage.class));

		assertThatThrownBy(() -> sender.sendVerificationCode(Email.of("user@example.com"), "123456"))
			.isInstanceOf(MailDeliveryException.class)
			.hasCause(cause);
	}

	@Test
	@DisplayName("로그용 받는 사람은 첫 글자와 도메인만 남긴다")
	void masksRecipient() {
		assertThat(SmtpAuthMailSender.mask(Email.of("user@example.com"))).isEqualTo("u***@example.com");
	}

	@Test
	@DisplayName("재설정 메일 로그에는 가린 받는 사람, 메일 종류, 성공 여부만 남고 링크는 남지 않는다")
	void logsResetMailWithoutLink(CapturedOutput output) {
		String link = "http://localhost:5173/password/reset?token=secret-token";
		sender.sendPasswordResetLink(Email.of("user@example.com"), link);
		willThrow(new MailSendException("user@example.com down")).given(javaMailSender)
			.send(any(SimpleMailMessage.class));
		catchThrowable(() -> sender.sendPasswordResetLink(Email.of("user@example.com"), link));

		assertThat(output).contains("메일 발송 성공 type=password-reset to=u***@example.com")
			.contains("메일 발송 실패 type=password-reset to=u***@example.com")
			.doesNotContain("secret-token")
			.doesNotContain("user@example.com");
	}
}
