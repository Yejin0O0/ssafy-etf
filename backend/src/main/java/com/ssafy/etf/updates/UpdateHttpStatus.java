package com.ssafy.etf.updates;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 소식 출처의 HTTP 오류 상태를 재시도 표의 유형으로 나눈다. 5xx·408·429는 ① 일시적 실패, 404·410(그 파일·기업이 없다)은
 * ④ 검증 실패로 그 건만 건너뛴다. 그 밖(401·403 등)은 ③ 인증·요청 오류로 작업을 멈춘다.
 */
final class UpdateHttpStatus {

	private UpdateHttpStatus() {
		// 인스턴스를 만들지 않는다
	}

	static BatchErrorType errorType(int status) {
		if (status >= 500 || status == 408 || status == 429) {
			return BatchErrorType.TRANSIENT_CALL;
		}
		return status == 404 || status == 410 ? BatchErrorType.VALIDATION : BatchErrorType.AUTH_REQUEST;
	}
}
