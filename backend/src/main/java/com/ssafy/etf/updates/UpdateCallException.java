package com.ssafy.etf.updates;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * ETF 소식 출처(DART·SEC) 호출 실패. 재시도 표의 유형으로 나눈다(data-pipeline.md '호출 간격과 설정').
 * 메시지에 키·User-Agent 연락처·요청 주소·응답 본문을 넣지 않는다. 그래서 원인 예외도 붙이지 않는다
 * (HTTP 클라이언트 예외 메시지에는 키가 든 요청 주소가 들어 있다).
 */
public class UpdateCallException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final BatchErrorType errorType;

	public UpdateCallException(BatchErrorType errorType, String message) {
		super(message);
		this.errorType = errorType;
	}

	public BatchErrorType errorType() {
		return errorType;
	}

	/** ① 일시적 호출 실패라 다시 부를 수 있다 */
	public boolean isTransient() {
		return errorType == BatchErrorType.TRANSIENT_CALL;
	}
}
