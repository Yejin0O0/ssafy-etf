package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * ETF 소식 테이블 스키마 (ERD 9절, Issue #346). Flyway만으로 만들어진 스키마를 본다.
 */
@DbTest
class UpdateTableSchemaTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("빈 DB에 Flyway만 적용해도 ETF 소식 테이블 7개가 만들어진다")
	void createsUpdateTables() {
		List<String> tables = jdbc.queryForList(
			"SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()", String.class);

		assertThat(tables).contains("update_company", "update_item", "update_source_text", "update_explanation",
			"etf_info_change", "update_source_state", "bok_rate_meeting");
	}

	@Test
	@DisplayName("칼럼은 ERD 9절과 같다")
	void columnsMatchErd() {
		assertThat(columns("update_company")).containsExactly("id", "market", "company_key", "corp_code", "cik",
			"name", "is_target", "needs_backfill", "synced_at");
		assertThat(columns("update_item")).containsExactly("id", "source", "source_key", "update_type", "title",
			"published_date", "published_at", "source_url", "target_kind", "company_id", "etf_ticker",
			"corrects_item_id", "is_correction", "payload", "status", "attempt_count", "last_error", "created_at",
			"updated_at");
		assertThat(columns("update_source_text")).containsExactly("update_item_id", "text", "text_hash",
			"created_at");
		assertThat(columns("update_explanation")).containsExactly("update_item_id", "content", "generator", "model",
			"prompt_version", "check_result", "created_at");
		assertThat(columns("etf_info_change")).containsExactly("id", "ticker", "base_date", "field", "before_value",
			"after_value", "created_at");
		assertThat(columns("update_source_state")).containsExactly("source", "last_success_at",
			"last_success_date");
		assertThat(columns("bok_rate_meeting")).containsExactly("meeting_date", "statement_url");
	}

	@Test
	@DisplayName("키는 ERD 9절과 같다: 기업 연결표는 (market, company_key), 소식은 (source, source_key) 유니크")
	void keysMatchErd() {
		assertThat(keyColumns("update_company", "PRIMARY")).containsExactly("id");
		assertThat(keyColumns("update_company", "uk_update_company_market_key")).containsExactly("market",
			"company_key");
		assertThat(keyColumns("update_item", "PRIMARY")).containsExactly("id");
		assertThat(keyColumns("update_item", "uk_update_item_source_key")).containsExactly("source", "source_key");
		assertThat(keyColumns("update_source_text", "PRIMARY")).containsExactly("update_item_id");
		assertThat(keyColumns("update_explanation", "PRIMARY")).containsExactly("update_item_id");
		assertThat(keyColumns("update_source_state", "PRIMARY")).containsExactly("source");
		assertThat(keyColumns("bok_rate_meeting", "PRIMARY")).containsExactly("meeting_date");
	}

	@Test
	@DisplayName("소식은 기업 연결표·ETF·원 공시를, 발췌·해설은 소식을, 기본 정보 변경은 ETF를 가리킨다")
	void foreignKeysMatchErd() {
		assertThat(referencedTable("update_item", "company_id")).isEqualTo("update_company");
		assertThat(referencedTable("update_item", "etf_ticker")).isEqualTo("etf");
		assertThat(referencedTable("update_item", "corrects_item_id")).isEqualTo("update_item");
		assertThat(referencedTable("update_source_text", "update_item_id")).isEqualTo("update_item");
		assertThat(referencedTable("update_explanation", "update_item_id")).isEqualTo("update_item");
		assertThat(referencedTable("etf_info_change", "ticker")).isEqualTo("etf");
	}

	@Test
	@DisplayName("같은 출처·출처 키의 소식은 한 행만 저장된다")
	void rejectsDuplicateItem() {
		insertItem();

		assertThatThrownBy(this::insertItem).isInstanceOf(DuplicateKeyException.class);
	}

	private void insertItem() {
		jdbc.update("""
			INSERT INTO update_item (source, source_key, update_type, title, published_date, source_url, target_kind,
				is_correction, status, attempt_count, created_at, updated_at)
			VALUES ('BOK', '2026-12-01', 'BASE_RATE', '기준금리 결정', '2026-12-01',
				'https://www.bok.or.kr/', 'MARKET', FALSE, 'COLLECTED', 0,
				'2026-12-01 00:00:00', '2026-12-01 00:00:00')
			""");
	}

	private List<String> columns(String table) {
		return jdbc.queryForList("""
			SELECT column_name FROM information_schema.columns
			WHERE table_schema = DATABASE() AND table_name = ?
			ORDER BY ordinal_position
			""", String.class, table);
	}

	private List<String> keyColumns(String table, String constraint) {
		return jdbc.queryForList("""
			SELECT column_name FROM information_schema.key_column_usage
			WHERE table_schema = DATABASE() AND table_name = ? AND constraint_name = ?
			ORDER BY ordinal_position
			""", String.class, table, constraint);
	}

	private String referencedTable(String table, String column) {
		return jdbc.queryForObject("""
			SELECT referenced_table_name FROM information_schema.key_column_usage
			WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
			  AND referenced_table_name IS NOT NULL
			""", String.class, table, column);
	}
}
