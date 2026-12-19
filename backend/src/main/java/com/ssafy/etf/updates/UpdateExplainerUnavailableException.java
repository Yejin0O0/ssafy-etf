package com.ssafy.etf.updates;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 해설 LLM을 부를 수 없다. 시도로 세지 않고 남은 소식을 다음 실행으로 미룬다(UPD-06 보충). 메시지에 키·원문·해설을 넣지 않는다.
 */
public class UpdateExplainerUnavailableException extends RuntimeException {

	private final BatchErrorType errorType;

	public UpdateExplainerUnavailableException(BatchErrorType errorType, String message) {
		super(message);
		this.errorType = errorType;
	}

	public UpdateExplainerUnavailableException(BatchErrorType errorType, String message, Throwable cause) {
		super(message, cause);
		this.errorType = errorType;
	}

	public BatchErrorType errorType() {
		return errorType;
	}
}
