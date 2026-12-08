package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * ETF 데이터 테이블 마이그레이션 파일 자체의 규칙 (Issue #28). DB 없이 파일만 읽는다.
 */
class EtfDataMigrationFileTest {

	private static final String MIGRATION = "db/migration/V5__create_etf_data_tables.sql";

	@Test
	@DisplayName("ETF 데이터 마이그레이션은 테이블만 만들고 데이터를 넣지 않는다")
	void migrationHasNoDataStatements() throws IOException {
		assertThat(statements())
			.isNotEmpty()
			.allSatisfy(statement -> assertThat(statement).startsWithIgnoringCase("CREATE TABLE"));
	}

	@Test
	@DisplayName("ETF 데이터 마이그레이션은 DB 이름을 적지 않아 local(etf)·dummy(etf_dummy) 어느 DB에도 같은 스키마로 적용된다")
	void migrationDoesNotNameSchema() throws IOException {
		assertThat(statements())
			.noneMatch(statement -> statement.matches("(?is).*\\bUSE\\s+\\S+.*"))
			.noneMatch(statement -> statement.matches("(?is).*\\b(TABLE|LIKE|REFERENCES)\\s+`?\\w+`?\\s*\\..*"));
	}

	/** 주석을 지우고 세미콜론으로 나눈 SQL 문장. */
	private static List<String> statements() throws IOException {
		String sql;
		try (InputStream in = new ClassPathResource(MIGRATION).getInputStream()) {
			sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		String withoutComments = sql.replaceAll("(?m)--.*$", "").replaceAll("(?s)/\\*.*?\\*/", "");
		return Arrays.stream(withoutComments.split(";"))
			.map(String::strip)
			.filter(statement -> !statement.isEmpty())
			.toList();
	}
}
