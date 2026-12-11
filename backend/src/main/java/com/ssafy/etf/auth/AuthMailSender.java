package com.ssafy.etf.auth;

import com.ssafy.etf.member.Email;

/**
 * 인증 메일을 보낸다 (인증 설계 01 메일 발송). 자동 테스트에서는 가짜 발송부로 바꿔 보낸 내용을 확인한다.
 */
public interface AuthMailSender {

	/**
	 * 이메일 인증 코드를 보낸다 (MVP-A01).
	 *
	 * @throws MailDeliveryException 보내지 못했을 때
	 */
	void sendVerificationCode(Email to, String code);

	/**
	 * 비밀번호 재설정 링크를 보낸다 (MVP-A04).
	 *
	 * @throws MailDeliveryException 보내지 못했을 때
	 */
	void sendPasswordResetLink(Email to, String link);
}
