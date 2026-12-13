package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfSelection;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.FieldErrorResponse;
import com.ssafy.etf.support.DbTest;

/**
 * 게시글 작성의 ETF 태그 확인과 저장이 상장폐지 변경과 겹칠 때를 실제 테이블로 확인한다 (MVP-C03, Issue #195).
 */
@DbTest
@Import({PostService.class, EtfSelection.class, PostCreateFlowTest.Config.class})
class PostCreateFlowTest {

	private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

	@Autowired
	private PostService postService;
	@Autowired
	private DataSource dataSource;

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("상장폐지 변경이 커밋 전이면 등록은 그 커밋을 기다렸다가 ETF_NOT_SELECTABLE로 거절하고 저장하지 않는다")
	void waitsForDelistingAndRejects() throws Exception {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "동시태그회원");
		insertEtf(jdbc, "T96001");
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try (Connection delisting = dataSource.getConnection()) {
			delisting.setAutoCommit(false);
			try (PreparedStatement update = delisting.prepareStatement(
				"UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'T96001'")) {
				update.executeUpdate();
			}

			Future<Object> create = executor.submit(() -> {
				try {
					return postService.createPost(memberId, new PostCreateRequest("제목", "본문", "T96001"));
				} catch (BusinessException ex) {
					return ex;
				}
			});
			// 상장 상태 확인이 상장폐지 변경의 커밋을 기다리는지 본다
			Thread.sleep(500);
			assertThat(create).isNotDone();
			delisting.commit();

			Object result = create.get(10, TimeUnit.SECONDS);
			assertThat(result).isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getProperties().get(BusinessException.ERRORS))
					.asInstanceOf(InstanceOfAssertFactories.list(FieldErrorResponse.class))
					.extracting(FieldErrorResponse::code)
					.containsExactly("ETF_NOT_SELECTABLE"));
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM post WHERE member_id = ?", Integer.class, memberId))
				.isZero();
		} finally {
			executor.shutdownNow();
			// 트랜잭션 밖이라 직접 지운다
			jdbc.update("DELETE FROM post WHERE member_id = ?", memberId);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
			jdbc.update("DELETE FROM etf WHERE ticker = 'T96001'");
		}
	}

	private long insertMember(JdbcTemplate jdbc, String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, Timestamp.from(NOW), Timestamp.from(NOW),
			Timestamp.from(NOW));
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertEtf(JdbcTemplate jdbc, String ticker) {
		jdbc.update(
			"INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, 'LISTED', ?, ?)",
			ticker, "테스트ETF" + ticker, Timestamp.from(NOW), Timestamp.from(NOW));
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}
}
