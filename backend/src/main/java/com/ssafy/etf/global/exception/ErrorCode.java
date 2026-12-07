package com.ssafy.etf.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 오류 코드 (API 규약 7절). 공통 코드는 {@link CommonErrorCode}, 도메인 코드는 각 도메인 패키지의 enum이 구현한다.
 */
public interface ErrorCode {

	/** UPPER_SNAKE_CASE 오류 코드. 응답의 {@code code}로 나간다. */
	String name();

	HttpStatus status();
}
