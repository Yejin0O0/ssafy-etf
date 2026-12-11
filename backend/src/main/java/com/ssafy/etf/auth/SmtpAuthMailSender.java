package com.ssafy.etf.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.ssafy.etf.member.Email;

/**
 * 팀 Gmail 계정의 SMTP로 인증 메일을 보낸다 (인증 설계 01 메일 발송).
 * 로그에는 가린 받는 사람, 메일 종류, 성공 여부만 남기고 코드·재설정 링크와 본문은 남기지 않는다 (BE 컨벤션 7절).
 */
@Component
public class SmtpAuthMailSender implements AuthMailSender {

	private static final Logger log = LoggerFactory.getLogger(SmtpAuthMailSender.class);
	private static final String VERIFICATION_CODE = "verification-code";
	private static final String PASSWORD_RESET = "password-reset";

	private final JavaMailSender javaMailSender;
	private final String from;

	public SmtpAuthMailSender(JavaMailSender javaMailSender,
		@Value("${spring.mail.username:}")
		String from) {
		this.javaMailSender = javaMailSender;
		this.from = from;
	}

	@Override
	public void sendVerificationCode(Email to, String code) {
		send(to, VERIFICATION_CODE, "[ETF 시작 가이드] 이메일 인증 코드", "인증 코드: " + code
			+ "\n\n10분 안에 가입 화면에 입력해 주세요.\n직접 요청하지 않았다면 이 메일을 무시해 주세요.");
	}

	@Override
	public void sendPasswordResetLink(Email to, String link) {
		send(to, PASSWORD_RESET, "[ETF 시작 가이드] 비밀번호 재설정 링크", "아래 링크에서 새 비밀번호를 정해 주세요.\n\n"
			+ link + "\n\n링크는 30분 동안 한 번만 쓸 수 있어요.\n직접 요청하지 않았다면 이 메일을 무시해 주세요.");
	}

	private void send(Email to, String type, String subject, String text) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(from);
		message.setTo(to.value());
		message.setSubject(subject);
		message.setText(text);
		try {
			javaMailSender.send(message);
			log.info("메일 발송 성공 type={} to={}", type, mask(to));
		} catch (MailAuthenticationException ex) {
			// 계정·앱 비밀번호 설정 오류라 다시 시도해도 풀리지 않는다
			log.error("메일 발송 실패(SMTP 인증) type={} to={} cause={}", type, mask(to), rootCause(ex));
			throw new MailDeliveryException("메일을 보내지 못했습니다. type=" + type, ex);
		} catch (MailException ex) {
			// 예외 메시지에는 주소가 섞일 수 있어 원인 클래스만 남긴다
			log.warn("메일 발송 실패 type={} to={} cause={}", type, mask(to), rootCause(ex));
			throw new MailDeliveryException("메일을 보내지 못했습니다. type=" + type, ex);
		}
	}

	private static String rootCause(MailException ex) {
		return NestedExceptionUtils.getMostSpecificCause(ex).getClass().getName();
	}

	/** {@code user@example.com} → {@code u***@example.com} */
	static String mask(Email email) {
		String value = email.value();
		int at = value.indexOf('@');
		if (at <= 0) {
			return "***";
		}
		return value.charAt(0) + "***" + value.substring(at);
	}
}
