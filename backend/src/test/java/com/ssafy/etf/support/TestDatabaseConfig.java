package com.ssafy.etf.support;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

/**
 * {@code TEST_DB=local}이 아니면 MySQL 컨테이너를 띄워 데이터소스로 쓴다. 로컬 DB 구축과 같은 8.4다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestDatabaseConfig {

	static final String MODE_ENV = "TEST_DB";
	static final String LOCAL = "local";

	@Bean
	@ServiceConnection
	@ConditionalOnExpression("'${TEST_DB:}' != 'local'")
	MySQLContainer mysqlContainer() {
		return new MySQLContainer("mysql:8.4")
			.withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");
	}

	static boolean usesLocalDatabase() {
		return LOCAL.equals(System.getenv(MODE_ENV));
	}
}
