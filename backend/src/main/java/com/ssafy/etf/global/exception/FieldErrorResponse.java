package com.ssafy.etf.global.exception;

/**
 * 오류 응답 {@code errors}의 한 항목 (API 규약 6절). 사용자가 입력한 값은 담지 않는다.
 *
 * @param field 요청 필드 이름
 * @param code 필드 검증 오류 코드 (API 규약 7절). 예: {@code REQUIRED}
 * @param reason 개발자용 설명
 */
public record FieldErrorResponse(String field, String code, String reason) {
}
