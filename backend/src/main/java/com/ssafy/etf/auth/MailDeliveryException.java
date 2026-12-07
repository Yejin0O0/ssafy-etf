package com.ssafy.etf.auth;

/**
 * 메일을 보내지 못했다. 서비스가 {@code EXTERNAL_SERVICE_ERROR}로 바꿔 답한다.
 */
public class MailDeliveryException extends RuntimeException {

	public MailDeliveryException(String message, Throwable cause) {
		super(message, cause);
	}
}
