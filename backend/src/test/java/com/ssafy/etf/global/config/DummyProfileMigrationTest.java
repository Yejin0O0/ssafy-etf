package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * dummy 프로필로 BE를 켜면 더미 DB에 운영과 같은 스키마와 더미 데이터가 들어간다 (Issue #27).
 * <p>
 * 빈 더미 DB가 필요해 Docker로만 돈다(CI). 컨테이너 주소를 {@code DUMMY_DB_URL}로 넘겨 그 주소에 붙는지도 본다.
 */
@SpringBootTest(properties = "auth.jwt.secret=test-only-jwt-secret-0123456789abcdef")
@ActiveProfiles("dummy")
@Testcontainers(disabledWithoutDocker = true)
// 서버 시작 로그를 보려고 컨텍스트가 뜨기 전(beforeAll)부터 출력을 잡는다
@ExtendWith(OutputCaptureExtension.class)
class DummyProfileMigrationTest {

	@Container
	static final MySQLContainer DUMMY_DB = new MySQLContainer("mysql:8.4")
		.withDatabaseName("etf_dummy")
		.withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

	@Autowired
	private DataSource dataSource;

	@Autowired
	private Environment environment;

	@DynamicPropertySource
	static void dummyDb(DynamicPropertyRegistry registry) {
		registry.add("DUMMY_DB_URL", DUMMY_DB::getJdbcUrl);
		registry.add("DB_USERNAME", DUMMY_DB::getUsername);
		registry.add("DB_PASSWORD", DUMMY_DB::getPassword);
	}

	@Test
	@DisplayName("DUMMY_DB_URL로 준 더미 DB에 붙는다")
	void connectsToDummyDbUrl() throws SQLException {
		try (Connection connection = dataSource.getConnection()) {
			String dummyDbAddress = DUMMY_DB.getHost() + ":" + DUMMY_DB.getMappedPort(MySQLContainer.MYSQL_PORT);
			assertThat(connection.getMetaData().getURL()).contains(dummyDbAddress + "/etf_dummy");
			assertThat(connection.getCatalog()).isEqualTo("etf_dummy");
		}
	}

	@Test
	@DisplayName("운영과 같은 스키마 마이그레이션을 모두 적용한다")
	void appliesSameSchemaMigrations() throws IOException {
		List<String> applied = jdbc().queryForList(
			"SELECT script FROM flyway_schema_history WHERE version IS NOT NULL AND success = 1", String.class);

		assertThat(applied).containsExactlyInAnyOrderElementsOf(schemaMigrationFiles());
	}

	@Test
	@DisplayName("dummy-data의 더미 데이터 마이그레이션을 적용한다")
	void appliesDummyData() {
		List<String> repeatable = jdbc().queryForList(
			"SELECT script FROM flyway_schema_history WHERE version IS NULL AND success = 1", String.class);

		assertThat(repeatable).isNotEmpty().allMatch(script -> script.startsWith("R__"));
		assertThat(jdbc().queryForObject("SELECT COUNT(*) FROM member WHERE nickname LIKE '더미%'", Integer.class))
			.isPositive();
	}

	@Test
	@DisplayName("공개 테이블에 더미 ETF가 들어 있고 공개 기준일로 조회된다")
	void publishesDummyEtfs() {
		Integer visible = jdbc().queryForObject("""
			SELECT COUNT(DISTINCT d.ticker) FROM etf_price_daily d
			JOIN publish_state p ON p.id = 1 AND d.base_date <= p.published_base_date
			JOIN etf e ON e.ticker = d.ticker AND e.name LIKE '더미%'
			""", Integer.class);

		assertThat(visible).isGreaterThanOrEqualTo(30);
		assertThat(jdbc().queryForObject("SELECT COUNT(*) FROM etf_staging", Integer.class)).isZero();
	}

	@Test
	@DisplayName("더미 ETF 임베딩이 들어 있고, 서버가 뜰 때 메모리에 올린 임베딩 개수가 0보다 크다 (Issue #177)")
	void loadsDummyEmbeddingsOnStartup(CapturedOutput output) {
		assertThat(jdbc().queryForObject("SELECT COUNT(*) FROM etf_embedding WHERE ticker LIKE 'D%'", Integer.class))
			.isPositive();
		assertThat(Pattern.compile("임베딩을 메모리에 올렸다\\. model=\\S+, count=([1-9][0-9]*), skipped=0")
			.matcher(output.getAll()).find()).isTrue();
	}

	@Test
	@DisplayName("배치 자동 실행이 꺼져 있다")
	void disablesBatch() {
		assertThat(environment.getProperty("etf.batch.enabled", Boolean.class)).isFalse();
	}

	private JdbcTemplate jdbc() {
		return new JdbcTemplate(dataSource);
	}

	private static List<String> schemaMigrationFiles() throws IOException {
		Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V*.sql");
		return Arrays.stream(files).map(Resource::getFilename).toList();
	}
}
