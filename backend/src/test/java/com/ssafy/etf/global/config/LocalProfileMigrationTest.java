package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.ssafy.etf.support.TestDatabaseCondition;
import com.ssafy.etf.support.TestDatabaseConfig;

/**
 * local 프로필로 BE를 켜면 더미 데이터가 들어가지 않는다 (Issue #27).
 * <p>
 * {@code TEST_DB=local}이면 실제 로컬 {@code etf} DB를, 아니면 MySQL 컨테이너를 쓴다.
 */
@SpringBootTest(properties = "auth.jwt.secret=test-only-jwt-secret-0123456789abcdef")
@ActiveProfiles("local")
@Import(TestDatabaseConfig.class)
@ExtendWith(TestDatabaseCondition.class)
class LocalProfileMigrationTest {

	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("더미 데이터 마이그레이션(R__)을 적용하지 않는다")
	void doesNotApplyDummyData() {
		Integer repeatable = new JdbcTemplate(dataSource)
			.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE script LIKE 'R\\_\\_%'", Integer.class);

		assertThat(repeatable).isZero();
	}
}
