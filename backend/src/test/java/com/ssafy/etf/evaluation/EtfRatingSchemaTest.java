package com.ssafy.etf.evaluation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * ETF 평가 테이블 (ERD 5절, MVP-D08·D09, Issue #238).
 */
@DbTest
class EtfRatingSchemaTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-14T00:00:00Z"));

	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("한 회원은 같은 ETF에 평가 행을 하나만 가진다")
	void memberHasOneRatingPerEtf() {
		long memberId = insertMember("평가회원1");
		insertEtf("D38001");
		insertRating(memberId, "D38001", "LIKE");

		assertThatThrownBy(() -> insertRating(memberId, "D38001", "DISLIKE"))
			.isInstanceOf(DuplicateKeyException.class);
		assertThat(countRatings("D38001")).isEqualTo(1);
	}

	@Test
	@DisplayName("서로 다른 회원은 같은 ETF에 각자 평가하고, 한 회원은 다른 ETF에도 평가한다")
	void differentMembersAndEtfsAreSeparateRows() {
		long first = insertMember("평가회원1");
		long second = insertMember("평가회원2");
		insertEtf("D38001");
		insertEtf("D38002");

		insertRating(first, "D38001", "LIKE");
		insertRating(second, "D38001", "DISLIKE");
		insertRating(first, "D38002", "LIKE");

		assertThat(countRatings("D38001")).isEqualTo(2);
		assertThat(countRatings("D38002")).isEqualTo(1);
	}

	@Test
	@DisplayName("평가 값은 LIKE와 DISLIKE만 저장한다")
	void ratingAcceptsOnlyLikeAndDislike() {
		long memberId = insertMember("평가회원1");
		insertEtf("D38001");

		// CHECK 제약 위반(MySQL 3819)은 Spring이 분류하지 않아 UncategorizedSQLException으로 온다
		assertThatThrownBy(() -> insertRating(memberId, "D38001", "NONE"))
			.isInstanceOf(UncategorizedSQLException.class)
			.hasMessageContaining("ck_etf_rating_value");
		assertThat(countRatings("D38001")).isZero();
	}

	@Test
	@DisplayName("회원이 탈퇴하면 그 회원의 평가가 집계에서 빠지고 다른 회원의 평가는 남는다")
	void deletingMemberRemovesItsRatings() {
		long leaving = insertMember("평가회원1");
		long staying = insertMember("평가회원2");
		insertEtf("D38001");
		insertRating(leaving, "D38001", "LIKE");
		insertRating(staying, "D38001", "LIKE");

		jdbc.update("DELETE FROM member WHERE id = ?", leaving);

		assertThat(countRatings("D38001")).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT member_id FROM etf_rating WHERE etf_ticker = 'D38001'", Long.class))
			.isEqualTo(staying);
	}

	@Test
	@DisplayName("ETF 하나에는 시연용 예시 평가 행이 하나만 있고 개수는 음수가 아니다")
	void demoRatingIsOneRowPerEtfWithNonNegativeCounts() {
		insertEtf("D38001");
		jdbc.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES ('D38001', 3, 1)");

		assertThatThrownBy(() -> jdbc
			.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES ('D38001', 1, 1)"))
			.isInstanceOf(DuplicateKeyException.class);
		insertEtf("D38002");
		assertThatThrownBy(() -> jdbc
			.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES ('D38002', -1, 0)"))
			.isInstanceOf(UncategorizedSQLException.class)
			.hasMessageContaining("ck_etf_rating_demo_counts");
	}

	@Test
	@DisplayName("없는 ETF에는 평가도 시연용 예시 평가도 넣을 수 없다")
	void ratingNeedsExistingEtf() {
		long memberId = insertMember("평가회원1");

		assertThatThrownBy(() -> insertRating(memberId, "D99999", "LIKE"))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc
			.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES ('D99999', 1, 1)"))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	private long insertMember(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, NOW, NOW, NOW);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertEtf(String ticker) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, ?, 'LISTED', ?, ?)", ticker, "테스트ETF" + ticker, NOW, NOW);
	}

	private void insertRating(long memberId, String ticker, String rating) {
		jdbc.update("INSERT INTO etf_rating (member_id, etf_ticker, rating, created_at, updated_at) "
			+ "VALUES (?, ?, ?, ?, ?)", memberId, ticker, rating, NOW, NOW);
	}

	private int countRatings(String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_rating WHERE etf_ticker = ?", Integer.class, ticker);
	}
}
