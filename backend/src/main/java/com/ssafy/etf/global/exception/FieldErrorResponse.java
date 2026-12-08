package com.ssafy.etf.global.exception;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 오류 응답 {@code errors}의 한 항목 (API 규약 6절). 사용자가 입력한 값은 담지 않는다.
 *
 * @param field 요청 필드 이름
 * @param code 필드 검증 오류 코드 (API 규약 7절). 예: {@code REQUIRED}
 * @param reason 개발자용 설명
 */
public record FieldErrorResponse(
	@Schema(requiredMode = REQUIRED, example = "email") String field,
	@Schema(requiredMode = REQUIRED, description = "필드 검증 오류 코드 (API 규약 7절)", example = "INVALID_FORMAT") String code,
	@Schema(requiredMode = REQUIRED, description = "개발자용 설명. 화면에 그대로 띄우지 않는다") String reason) {
}
