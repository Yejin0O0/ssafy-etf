package com.ssafy.etf.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

/**
 * DB 테스트용 MySQL. compose.yaml과 같은 버전을 Docker로 띄운다 (BE 컨벤션 8절). H2는 쓰지 않는다.
 * 테스트를 돌리려면 Docker가 켜져 있어야 한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MySqlTestcontainersConfig {

	@Bean
	@ServiceConnection
	MySQLContainer mySqlContainer() {
		return new MySQLContainer("mysql:8.4");
	}
}
