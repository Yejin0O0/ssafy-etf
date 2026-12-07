package com.ssafy.etf.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;

import com.ssafy.etf.auth.ProblemResponseWriter;
import com.ssafy.etf.auth.SecurityConfig;

/**
 * Controller 테스트용 {@link WebMvcTest}. 실제 보안 설정을 함께 띄워 인증 필요 여부까지 확인한다 (BE 컨벤션 8절).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WebMvcTest
@Import({SecurityConfig.class, ProblemResponseWriter.class})
public @interface ApiSliceTest{

	@AliasFor(annotation = WebMvcTest.class, attribute = "controllers")
	Class<?>[] value() default {};
}
