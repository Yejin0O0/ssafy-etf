package com.ssafy.etf.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Mapper SQL을 실제 MySQL로 확인하는 테스트 (BE 컨벤션 8절). Flyway 마이그레이션을 적용하고, 테스트마다 롤백한다.
 * <ul>
 *   <li>기본: Testcontainers MySQL. Docker가 없으면 테스트를 건너뛴다(CI는 Docker로 돈다).</li>
 *   <li>환경변수 {@code TEST_DB=local}: 로컬 MySQL의 {@code etf} DB를 쓴다(계정은 {@code backend/.env}).</li>
 * </ul>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(TestDatabaseConfig.class)
@ExtendWith(TestDatabaseCondition.class)
// @formatter:off (팀 포매터는 어노테이션 타입의 { 앞 공백과 빈 본문 줄바꿈을 지워 Checkstyle과 맞지 않는다)
public @interface DbTest {
}
// @formatter:on
