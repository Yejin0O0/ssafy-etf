package com.ssafy.etf.global.exception;

import java.util.Map;

/**
 * 업무 규칙을 만족하지 못할 때 던지는 예외의 부모 (BE 컨벤션 6절).
 * 도메인 예외는 이 클래스를 상속해 상황을 이름으로 드러낸다. 예: {@code MemberNotFoundException}
 */
public class BusinessException extends RuntimeException {

	/** 다시 요청할 수 있을 때까지 남은 초. 응답 본문과 {@code Retry-After} 헤더로 나간다 */
	public static final String RETRY_AFTER_SECONDS = "retryAfterSeconds";
	/** 필드 검증 오류 목록({@link FieldErrorResponse}). 주면 응답의 {@code errors}를 이 값으로 바꾼다 (API 규약 7절) */
	public static final String ERRORS = "errors";

	private final transient ErrorCode errorCode;
	private final transient Map<String, Object> properties;

	/**
	 * @param errorCode 응답의 상태와 {@code code}
	 * @param detail 개발자가 원인을 파악하기 위한 설명. 응답의 {@code detail}로 나가며 FE는 화면에 띄우지 않는다
	 */
	public BusinessException(ErrorCode errorCode, String detail) {
		this(errorCode, detail, Map.of());
	}

	/**
	 * @param properties 응답 본문에 더할 값. 예: 남은 횟수 {@code remainingAttempts} (API 규약 6절 확장 필드)
	 */
	public BusinessException(ErrorCode errorCode, String detail, Map<String, Object> properties) {
		super(detail);
		this.errorCode = errorCode;
		this.properties = Map.copyOf(properties);
	}

	/**
	 * @param cause 이 오류를 일으킨 예외. 원인을 추적하려고 잇고, 응답에는 담지 않는다
	 */
	public BusinessException(ErrorCode errorCode, String detail, Throwable cause) {
		super(detail, cause);
		this.errorCode = errorCode;
		this.properties = Map.of();
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	public Map<String, Object> getProperties() {
		return properties;
	}
}
