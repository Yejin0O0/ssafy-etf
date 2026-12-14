package com.ssafy.etf.datacollect;

/**
 * ETFro 종목 JSON 호출 실패. 메시지에는 상태 코드나 예외 종류만 담고 응답 본문은 담지 않는다.
 */
public class EtfroCallException extends RuntimeException {

	/** 재시도 표(data-pipeline.md)에서 어떻게 처리할지 */
	public enum Kind {
		/** ① 네트워크 오류, 타임아웃, 408, 5xx. 간격을 늘려 다시 부른다 */
		TRANSIENT,
		/** ① 429. 간격을 늘려 다시 부른다 */
		RATE_LIMITED,
		/** ③ 400·401·403과 그 밖의 요청 오류. 다시 부르지 않고 작업을 멈춘다 */
		AUTH_REQUEST,
		/** 404·410. ETFro에 아직 없는 종목(신규 상장 등)으로 보고 ② 데이터 미반영으로 센다 */
		NOT_FOUND
	}

	private final Kind kind;

	public EtfroCallException(Kind kind, String message, Throwable cause) {
		super(message, cause);
		this.kind = kind;
	}

	public Kind kind() {
		return kind;
	}
}
