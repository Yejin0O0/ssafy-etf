package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.etf.EtfSelection;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;

/**
 * 게시글 수정을 실제 테이블로 확인한다: 저장 값, 기존·새 태그, 삭제된 글 (MVP-C04, Issue #201).
 */
@DbTest
@Import({PostService.class, EtfSelection.class, PostUpdateFlowTest.Config.class})
class PostUpdateFlowTest {

	private static final Instant CREATED = Instant.parse("2026-12-13T00:00:00Z");
	private static final Instant NOW = Instant.parse("2026-12-14T00:00:00Z");

	@Autowired
	private PostService postService;
	@Autowired
	private JdbcTemplate jdbc;

	private long authorId;

	@BeforeEach
	void setUp() {
		authorId = insertMember("수정작성자");
		insertEtf("T97001", "LISTED");
		insertEtf("T97002", "LISTED");
		insertEtf("T97009", "DELISTED");
	}

	@Test
	@DisplayName("수정하면 제목·본문·태그와 updated_at이 바뀌고 상세에 updatedAt이 생긴다")
	void updateSavesValuesAndUpdatedAt() {
		long postId = insertPost(authorId, null);

		PostDetailItem updated = postService.updatePost(postId, authorId,
			new PostUpdateRequest("새 제목", "새 본문", "T97001"));

		assertThat(updated.title()).isEqualTo("새 제목");
		assertThat(updated.content()).isEqualTo("새 본문");
		assertThat(updated.etfTicker()).isEqualTo("T97001");
		assertThat(updated.updatedAt()).isEqualTo(NOW.atOffset(ZoneOffset.ofHours(9)));
	}

	@Test
	@DisplayName("상장폐지된 기존 태그는 그대로 두고 저장할 수 있다")
	void keepsDelistedExistingTag() {
		long postId = insertPost(authorId, "T97009");

		PostDetailItem updated = postService.updatePost(postId, authorId,
			new PostUpdateRequest("새 제목", "본문", "T97009"));

		assertThat(updated.etfTicker()).isEqualTo("T97009");
		assertThat(updated.etfIsDelisted()).isTrue();
	}

	@Test
	@DisplayName("기존 태그를 빼거나 다른 상장 ETF로 바꿀 수 있다")
	void removesOrReplacesTag() {
		long removed = insertPost(authorId, "T97009");
		long replaced = insertPost(authorId, "T97009");

		assertThat(postService.updatePost(removed, authorId, new PostUpdateRequest("제목", "본문", null)).etfTicker())
			.isNull();
		assertThat(postService.updatePost(replaced, authorId, new PostUpdateRequest("제목", "본문", "T97002"))
			.etfTicker()).isEqualTo("T97002");
	}

	@Test
	@DisplayName("다른 태그로 바꿀 때 상장폐지된 ETF는 ETF_NOT_SELECTABLE로 거절하고 글은 그대로다")
	void rejectsDelistedNewTag() {
		long postId = insertPost(authorId, "T97001");

		assertThatThrownBy(() -> postService.updatePost(postId, authorId,
			new PostUpdateRequest("새 제목", "본문", "T97009")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		assertThat(jdbc.queryForObject("SELECT title FROM post WHERE id = ?", String.class, postId))
			.isEqualTo("제목");
	}

	@Test
	@DisplayName("삭제된 글은 작성자든 남이든 404 POST_NOT_FOUND다")
	void deletedPostIsNotFound() {
		long postId = insertPost(authorId, null);
		jdbc.update("UPDATE post SET deleted_at = ? WHERE id = ?", Timestamp.from(CREATED), postId);
		long otherId = insertMember("수정남");

		assertThatThrownBy(() -> postService.updatePost(postId, authorId, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> postService.updatePost(postId, otherId, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOf(PostNotFoundException.class);
	}

	@Test
	@DisplayName("작성자가 탈퇴한 글(member_id 없음)은 누구도 수정할 수 없다")
	void withdrawnAuthorPostIsForbidden() {
		long postId = insertPost(null, null);

		assertThatThrownBy(() -> postService.updatePost(postId, authorId, new PostUpdateRequest("제목", "본문", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
	}

	private long insertMember(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, Timestamp.from(CREATED), Timestamp.from(CREATED),
			Timestamp.from(CREATED));
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertEtf(String ticker, String status) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트ETF" + ticker, status, Timestamp.from(CREATED), Timestamp.from(CREATED));
	}

	private long insertPost(Long memberId, String etfTicker) {
		jdbc.update("INSERT INTO post (member_id, title, content, etf_ticker, created_at) VALUES (?, '제목', '본문', ?, ?)",
			memberId, etfTicker, Timestamp.from(CREATED));
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}

		@Bean
		JdbcTemplate jdbcTemplate(javax.sql.DataSource dataSource) {
			return new JdbcTemplate(dataSource);
		}
	}
}
