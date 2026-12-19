package com.ssafy.etf.updates;

/**
 * GMS가 이 소식의 요청만 거절했다(HTTP 400). 키·한도 오류와 달리 시도 실패로 세고 다음 소식을 이어서 시도한다. 메시지에 키·원문·해설을 넣지 않는다.
 */
public class UpdateExplainerRejectedException extends RuntimeException {

	public UpdateExplainerRejectedException(String message, Throwable cause) {
		super(message, cause);
	}
}
