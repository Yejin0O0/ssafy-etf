package com.ssafy.etf.auth;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.ssafy.etf.member.Email;

/**
 * 실제로 보내지 않고 보낸 인증 메일을 모아 두는 발송부 (인증 설계 01 메일 발송).
 * 재설정 링크 발송을 붙잡아 느린 SMTP처럼 쓸 수 있다.
 */
class FakeAuthMailSender implements AuthMailSender {

	record SentCode(String to, String code) {
	}

	record SentResetLink(String to, String link) {

		/** 링크의 {@code token} 쿼리 값 */
		String token() {
			return link.substring(link.indexOf("token=") + "token=".length());
		}
	}

	private final List<SentCode> sent = new CopyOnWriteArrayList<>();
	private final List<SentResetLink> resetLinks = new CopyOnWriteArrayList<>();
	private volatile boolean failing;
	private volatile CountDownLatch resetLinkStarted = new CountDownLatch(0);
	private volatile CountDownLatch resetLinkGate = new CountDownLatch(0);

	@Override
	public void sendVerificationCode(Email to, String code) {
		if (failing) {
			throw new MailDeliveryException("테스트 발송 실패", null);
		}
		sent.add(new SentCode(to.value(), code));
	}

	@Override
	public void sendPasswordResetLink(Email to, String link) {
		resetLinkStarted.countDown();
		try {
			if (!resetLinkGate.await(10, TimeUnit.SECONDS)) {
				throw new MailDeliveryException("테스트 발송 시간 초과", null);
			}
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new MailDeliveryException("테스트 발송 중단", ex);
		}
		if (failing) {
			throw new MailDeliveryException("테스트 발송 실패", null);
		}
		resetLinks.add(new SentResetLink(to.value(), link));
	}

	/** 풀어 줄 때까지 재설정 링크 발송을 붙잡는다 */
	void holdResetLinks() {
		resetLinkStarted = new CountDownLatch(1);
		resetLinkGate = new CountDownLatch(1);
	}

	boolean awaitResetLinkStarted() throws InterruptedException {
		return resetLinkStarted.await(5, TimeUnit.SECONDS);
	}

	/** 붙잡은 재설정 링크 발송을 풀어 준다 */
	void releaseResetLinks() {
		resetLinkGate.countDown();
	}

	List<SentResetLink> resetLinks() {
		return resetLinks;
	}

	/** 마지막으로 보낸 재설정 링크의 증표 */
	String lastResetToken() {
		return resetLinks.getLast().token();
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
