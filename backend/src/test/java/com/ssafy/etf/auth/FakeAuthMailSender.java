package com.ssafy.etf.auth;

import java.util.ArrayList;
import java.util.List;

import com.ssafy.etf.member.Email;

/**
 * 실제로 보내지 않고 보낸 인증 메일을 모아 두는 발송부 (인증 설계 01 메일 발송).
 */
class FakeAuthMailSender implements AuthMailSender {

	record SentCode(String to, String code) {
	}

	private final List<SentCode> sent = new ArrayList<>();
	private boolean failing;

	@Override
	public void sendVerificationCode(Email to, String code) {
		if (failing) {
			throw new MailDeliveryException("테스트 발송 실패", null);
		}
		sent.add(new SentCode(to.value(), code));
	}

	List<SentCode> sent() {
		return sent;
	}

	/** 마지막으로 보낸 코드 */
	String lastCode() {
		return sent.getLast().code();
	}

	void failNext(boolean failing) {
		this.failing = failing;
	}
}
