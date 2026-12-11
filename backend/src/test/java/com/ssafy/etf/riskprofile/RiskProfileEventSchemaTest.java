package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 지표 이벤트 테이블 (ERD 3-2 event_log, MVP-T11).
 */
@DbTest
class RiskProfileEventSchemaTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-10T00:00:00Z"));
	private static final String ATTEMPT_ID = "11111111-1111-1111-1111-111111111111";

	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("같은 시도의 같은 이벤트는 두 번 들어가지 않는다")
	void attemptEventIsUnique() {
		insert("test_start", ATTEMPT_ID);

		assertThatThrownBy(() -> insert("test_start", ATTEMPT_ID)).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("같은 시도라도 시작과 결과 도달은 따로 들어간다")
	void startAndReachedOfSameAttempt() {
		insert("test_start", ATTEMPT_ID);
		insert("result_reached", ATTEMPT_ID);

		assertThat(count()).isEqualTo(2);
	}

	@Test
	@DisplayName("시도 ID가 없는 이벤트는 같은 종류라도 여러 번 들어간다")
	void eventsWithoutAttemptRepeat() {
		insert("share_view", null);
		insert("share_view", null);

		assertThat(count()).isEqualTo(2);
	}

	@Test
	@DisplayName("이벤트 행에 회원 ID 칼럼이 없다")
	void noMemberColumn() {
		assertThat(jdbc.queryForList("SELECT COLUMN_NAME FROM information_schema.COLUMNS "
			+ "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'event_log'", String.class))
			.containsExactlyInAnyOrder("id", "event_type", "attempt_id", "entry_path", "ref", "share_channel",
				"etf_ticker", "created_at");
	}

	private void insert(String eventType, String attemptId) {
		jdbc.update("INSERT INTO event_log (event_type, attempt_id, created_at) VALUES (?, ?, ?)", eventType,
			attemptId, NOW);
	}

	private int count() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM event_log", Integer.class);
	}
}
