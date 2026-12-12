package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 배치 운영 테이블 스키마 (ERD 8절, Issue #179). Flyway만으로 만들어진 스키마를 본다.
 */
@DbTest
class BatchTableSchemaTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("빈 DB에 Flyway만 적용해도 수집 이력·실패 종목·휴장일 테이블이 만들어진다")
	void createsBatchTables() {
		List<String> tables = jdbc.queryForList(
			"SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()", String.class);

		assertThat(tables).contains("batch_run_log", "batch_failed_item", "market_holiday");
	}

	@Test
	@DisplayName("키는 ERD 8절과 같다: 수집 이력은 (job_name, base_date) 유니크, 실패 종목은 (job_name, base_date, ticker) 기본키")
	void keysMatchErd() {
		assertThat(primaryKey("batch_run_log")).containsExactly("id");
		assertThat(uniqueKey("batch_run_log")).containsExactly("job_name", "base_date");
		assertThat(primaryKey("batch_failed_item")).containsExactly("job_name", "base_date", "ticker");
		assertThat(primaryKey("market_holiday")).containsExactly("holiday_date");
	}

	@Test
	@DisplayName("같은 작업·기준일의 수집 이력은 한 행만 저장된다")
	void rejectsDuplicateRunLog() {
		insertRunLog();

		assertThatThrownBy(this::insertRunLog).isInstanceOf(DuplicateKeyException.class);
	}

	private void insertRunLog() {
		jdbc.update("""
			INSERT INTO batch_run_log (job_name, base_date, status, retry_count, started_at, heartbeat_at)
			VALUES ('KRX_DAILY', '2026-12-04', 'RUNNING', 0, '2026-12-04 23:30:00', '2026-12-04 23:30:00')
			""");
	}

	private List<String> primaryKey(String table) {
		return keyColumns(table, "PRIMARY");
	}

	private List<String> uniqueKey(String table) {
		String name = jdbc.queryForObject("""
			SELECT constraint_name FROM information_schema.table_constraints
			WHERE table_schema = DATABASE() AND table_name = ? AND constraint_type = 'UNIQUE'
			""", String.class, table);
		return keyColumns(table, name);
	}

	private List<String> keyColumns(String table, String constraint) {
		return jdbc.queryForList("""
			SELECT column_name FROM information_schema.key_column_usage
			WHERE table_schema = DATABASE() AND table_name = ? AND constraint_name = ?
			ORDER BY ordinal_position
			""", String.class, table, constraint);
	}
}
