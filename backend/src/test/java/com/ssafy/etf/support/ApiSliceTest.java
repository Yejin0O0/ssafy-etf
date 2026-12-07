package com.ssafy.etf.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.auth.SecurityConfig;

/**
 * 웹 계층만 띄우는 Controller 테스트 (BE 컨벤션 8절). 실제 보안 설정을 함께 올려 인증 필요 여부와 오류 형식을 확인한다.
 * Access 토큰 확인은 {@link LoginTokenService} Mock으로 정한다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WebMvcTest
@Import(SecurityConfig.class)
@MockitoBean(types = LoginTokenService.class)
@ActiveProfiles("test")
// @formatter:off (DbTest와 같은 이유)
public @interface ApiSliceTest {
// @formatter:on

	/** 올릴 Controller. 비우면 모든 Controller */
	@AliasFor(annotation = WebMvcTest.class, attribute = "controllers")
	Class<?>[] value() default {};
}
