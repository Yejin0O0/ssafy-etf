package com.ssafy.etf.datacollect;

/**
 * KRX 호출 실패. 재시도 표의 ①(재시도 후에도 실패) 또는 ③이다. 메시지에 인증키·응답 본문을 넣지 않는다.
 */
public class KrxCallException extends RuntimeException {

	private final BatchErrorType errorType;

	public KrxCallException(BatchErrorType errorType, String message, Throwable cause) {
		super(message, cause);
		this.errorType = errorType;
	}

	public BatchErrorType errorType() {
		return errorType;
	}
}
