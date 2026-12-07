package com.ssafy.etf.global.exception;

/**
 * 업무 규칙을 만족하지 못할 때 던지는 예외의 부모 (BE 컨벤션 6절).
 * 도메인 예외는 이 클래스를 상속해 상황을 이름으로 드러낸다. 예: {@code MemberNotFoundException}
 */
public class BusinessException extends RuntimeException {

	private final transient ErrorCode errorCode;

	/**
	 * @param errorCode 응답의 상태와 {@code code}
	 * @param detail 개발자가 원인을 파악하기 위한 설명. 응답의 {@code detail}로 나가며 FE는 화면에 띄우지 않는다
	 */
	public BusinessException(ErrorCode errorCode, String detail) {
		super(detail);
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
