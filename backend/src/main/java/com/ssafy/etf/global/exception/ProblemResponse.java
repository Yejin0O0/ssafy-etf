package com.ssafy.etf.global.exception;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 오류 응답 본문의 명세용 모양 (API 규약 6절, ADR 0012). 실제 응답은 {@link GlobalExceptionHandler}와 보안 설정이
 * {@code ProblemDetail}로 만들고, 이 타입은 springdoc 명세의 {@code application/problem+json} 스키마로만 쓴다.
 * 모든 4xx·5xx 응답에 붙이는 일은 {@code OpenApiConfig}가 한다. 컨트롤러는 오류 응답에 {@code content}를 적지 않는다.
 */
@Schema(name = "ProblemResponse", description = "RFC 9457 Problem Details + code, errors")
public record ProblemResponse(
	@Schema(requiredMode = REQUIRED, example = "about:blank") String type,
	@Schema(requiredMode = REQUIRED, example = "Not Found") String title,
	@Schema(requiredMode = REQUIRED, example = "404") int status,
	@Schema(description = "개발자용 설명. 화면에 그대로 띄우지 않는다") String detail,
	@Schema(example = "/api/v1/members/2/follow") String instance,
	@Schema(requiredMode = REQUIRED, description = "오류 코드 (API 규약 7절)", example = "MEMBER_NOT_FOUND") String code,
	@Schema(requiredMode = REQUIRED, description = "필드별 검증 오류. 없으면 빈 배열") List<FieldErrorResponse> errors,
	@Schema(description = "남은 시도 횟수. AUTH_VERIFICATION_CODE_MISMATCH일 때만 있다", example = "3") Integer remainingAttempts,
	@Schema(description = "남은 초(Retry-After와 같다). TOO_MANY_REQUESTS일 때만", example = "42") Long retryAfterSeconds) {

	/** 오류 응답의 미디어 타입 */
	public static final String MEDIA_TYPE = "application/problem+json";
}
