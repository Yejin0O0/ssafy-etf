package com.ssafy.etf.updates;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 소식 출처의 HTTP 오류 상태를 재시도 표의 유형으로 나눈다. 5xx·408·429는 ① 일시적 실패, 그 밖은 ③ 인증·요청 오류다.
 */
final class UpdateHttpStatus {

	private UpdateHttpStatus() {}

	static BatchErrorType errorType(int status) {
		boolean transientStatus = status >= 500 || status == 408 || status == 429;
		return transientStatus ? BatchErrorType.TRANSIENT_CALL : BatchErrorType.AUTH_REQUEST;
	}
}
