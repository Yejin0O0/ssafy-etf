package com.ssafy.etf.global.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * 문자열 길이를 코드 포인트로 세어 상한을 검사한다. {@code @Size}는 UTF-16 길이를 세서 이모지 같은 서로게이트 쌍을 2자로 센다.
 * {@code null}은 통과시킨다. 누락은 {@code @NotBlank} 등으로 따로 검사한다.
 */
@Documented
@Constraint(validatedBy = MaxCodePointsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
// @formatter:off (팀 포매터는 어노테이션 타입의 { 앞 공백을 지워 Checkstyle과 맞지 않는다)
public @interface MaxCodePoints {
// @formatter:on
	/** 허용하는 최대 코드 포인트 수 */
	int value();

	String message() default "최대 {value}자까지 입력할 수 있습니다.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
