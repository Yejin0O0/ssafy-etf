package com.ssafy.etf.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * 진짜 MySQL(Testcontainers)과 Flyway 스키마로 앱 전체를 띄우는 테스트.
 * 테스트용 JWT 서명 키를 넣는다. 실제 키는 {@code backend/.env}에만 둔다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "auth.jwt.secret=test-only-jwt-secret-key-at-least-32-bytes-long!!")
@Import(MySqlTestcontainersConfig.class)
public @interface DbTest{}
