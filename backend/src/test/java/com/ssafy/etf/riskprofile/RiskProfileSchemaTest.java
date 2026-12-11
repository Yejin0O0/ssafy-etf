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
 * 투자성향 테스트 테이블 (ERD 3절, MVP-T04·T10·T12).
 */
@DbTest
class RiskProfileSchemaTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-10T00:00:00Z"));
	private static final String ANSWERS = "{\"q01\": \"q01-1\"}";

	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("같은 시도 ID의 응답 로그는 두 번 들어가지 않는다")
	void attemptIdIsUnique() {
		insertLog("11111111-1111-1111-1111-111111111111", null);

		assertThatThrownBy(() -> insertLog("11111111-1111-1111-1111-111111111111", null))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("회원이 탈퇴하면 응답 로그는 회원 ID만 비워 남기고, 회원 결과와 이전한 임시 결과는 지운다")
	void memberDeletion() {
		long memberId = insertMember("투자자1");
		insertLog("22222222-2222-2222-2222-222222222222", memberId);
		jdbc.update("INSERT INTO risk_profile_result (member_id, profile_type, investment_period, interest_topic, "
			+ "answers, question_version, completed_at, version) VALUES (?, 'S-M-I', '1년 안', '반도체', ?, 1, ?, 1)",
			memberId, ANSWERS, NOW);
		jdbc.update("INSERT INTO risk_profile_guest_result (result_id, profile_type, investment_period, "
			+ "interest_topic, answers, question_version, completed_at, created_at, claimed_member_id, claimed_at) "
			+ "VALUES ('33333333-3333-3333-3333-333333333333', 'S-M-I', '1년 안', '반도체', ?, 1, ?, ?, ?, ?)",
			ANSWERS, NOW, NOW, memberId, NOW);

		jdbc.update("DELETE FROM member WHERE id = ?", memberId);

		assertThat(jdbc.queryForObject("SELECT member_id FROM risk_profile_response_log WHERE attempt_id = ?",
			Long.class, "22222222-2222-2222-2222-222222222222")).isNull();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_result", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM risk_profile_guest_result", Integer.class)).isZero();
	}

	@Test
	@DisplayName("임시 결과 정리 조건에 쓰는 (claimed_at, created_at) 인덱스가 있다")
	void guestResultCleanupIndex() {
		assertThat(jdbc.queryForList("SELECT COLUMN_NAME FROM information_schema.STATISTICS "
			+ "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'risk_profile_guest_result' "
			+ "AND INDEX_NAME = 'idx_risk_profile_guest_result_claimed_created' ORDER BY SEQ_IN_INDEX", String.class))
			.containsExactly("claimed_at", "created_at");
	}

	private void insertLog(String attemptId, Long memberId) {
		jdbc.update("INSERT INTO risk_profile_response_log (attempt_id, member_id, result_id, answers, profile_type, "
			+ "investment_period, interest_topic, risk_limit, question_version, entry_path, channel, created_at) "
			+ "VALUES (?, ?, NULL, ?, 'S-M-I', '1년 안', '반도체', 4, 1, 'home', NULL, ?)",
			attemptId, memberId, ANSWERS, NOW);
	}

	private long insertMember(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, NOW, NOW, NOW);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}
}
