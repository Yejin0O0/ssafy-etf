package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.support.DbTest;

/**
 * 댓글 작성을 실제 테이블로 확인한다: 저장·목록 순서, 삭제된 글, 글 삭제와 겹칠 때 (MVP-C07, C05~C09 공통, Issue #202).
 */
@DbTest
@Import({CommentService.class, CommentCreateFlowTest.Config.class})
class CommentCreateFlowTest {

	private static final Instant EARLIER = Instant.parse("2026-12-13T00:00:00Z");
	private static final Instant NOW = Instant.parse("2026-12-14T00:00:00Z");

	@Autowired
	private CommentService commentService;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("쓴 댓글은 오래된 순 목록의 맨 아래에 있고, 같은 내용을 두 번 써도 둘 다 남는다")
	void appendsToEndAndAllowsDuplicates() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "댓글작성자");
		long postId = insertPost(jdbc, memberId);
		jdbc.update("INSERT INTO comment (post_id, member_id, content, created_at) VALUES (?, ?, '먼저 쓴 댓글', ?)",
			postId, memberId, Timestamp.from(EARLIER));

		CommentItem created = commentService.createComment(postId, memberId, new CommentCreateRequest("새 댓글"));
		commentService.createComment(postId, memberId, new CommentCreateRequest("새 댓글"));

		assertThat(created.content()).isEqualTo("새 댓글");
		assertThat(created.authorNickname()).isEqualTo("댓글작성자");
		assertThat(created.isOwner()).isTrue();
		assertThat(commentService.getComments(postId, memberId).items())
			.extracting(CommentItem::content)
			.containsExactly("먼저 쓴 댓글", "새 댓글", "새 댓글");
	}

	@Test
	@DisplayName("삭제된 글에는 댓글을 쓸 수 없다 (POST_NOT_FOUND)")
	void rejectsDeletedPost() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "삭제글댓글");
		long postId = insertPost(jdbc, memberId);
		jdbc.update("UPDATE post SET deleted_at = ? WHERE id = ?", Timestamp.from(EARLIER), postId);

		assertThatThrownBy(() -> commentService.createComment(postId, memberId, new CommentCreateRequest("댓글")))
			.isInstanceOf(PostNotFoundException.class);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE post_id = ?", Integer.class, postId))
			.isZero();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("글 삭제가 글 행을 잠근 동안 댓글 등록은 기다렸다가, 삭제가 커밋되면 저장하지 않고 POST_NOT_FOUND다")
	void waitsForPostDeletionAndRejects() throws Exception {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "동시댓글회원");
		long postId = insertPost(jdbc, memberId);
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try (Connection deleting = dataSource.getConnection()) {
			deleting.setAutoCommit(false);
			// 글 삭제와 같은 순서: 글 행을 FOR UPDATE로 잠그고 소프트 삭제한다 (ERD 6절)
			try (PreparedStatement lock = deleting.prepareStatement(
				"SELECT id FROM post WHERE id = ? AND deleted_at IS NULL FOR UPDATE")) {
				lock.setLong(1, postId);
				try (ResultSet ignored = lock.executeQuery()) {
					// 잠금만 잡는다
				}
			}
			try (PreparedStatement delete = deleting.prepareStatement(
				"UPDATE post SET deleted_at = UTC_TIMESTAMP(6) WHERE id = ?")) {
				delete.setLong(1, postId);
				delete.executeUpdate();
			}

			Future<Object> create = executor.submit(() -> {
				try {
					return commentService.createComment(postId, memberId, new CommentCreateRequest("늦은 댓글"));
				} catch (PostNotFoundException ex) {
					return ex;
				}
			});
			Thread.sleep(500);
			assertThat(create).isNotDone();
			deleting.commit();

			assertThat(create.get(10, TimeUnit.SECONDS)).isInstanceOf(PostNotFoundException.class);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comment WHERE post_id = ?", Integer.class, postId))
				.isZero();
		} finally {
			executor.shutdownNow();
			jdbc.update("DELETE FROM comment WHERE post_id = ?", postId);
			jdbc.update("DELETE FROM post WHERE id = ?", postId);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@DisplayName("글 삭제 직전에 저장된 댓글은 글이 삭제되면 함께 숨겨지고 댓글 수에도 들지 않는다")
	void hidesCommentSavedBeforeDeletion() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "직전댓글회원");
		long postId = insertPost(jdbc, memberId);
		commentService.createComment(postId, memberId, new CommentCreateRequest("직전 댓글"));

		jdbc.update("UPDATE post SET deleted_at = ? WHERE id = ?", Timestamp.from(NOW), postId);

		assertThatThrownBy(() -> commentService.getComments(postId, memberId))
			.isInstanceOf(PostNotFoundException.class);
		assertThat(jdbc.queryForObject(
			"SELECT COUNT(*) FROM comment c JOIN post p ON p.id = c.post_id AND p.deleted_at IS NULL "
				+ "WHERE c.post_id = ? AND c.deleted_at IS NULL",
			Integer.class, postId)).isZero();
	}

	private long insertMember(JdbcTemplate jdbc, String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, Timestamp.from(EARLIER), Timestamp.from(EARLIER),
			Timestamp.from(EARLIER));
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private long insertPost(JdbcTemplate jdbc, long memberId) {
		jdbc.update("INSERT INTO post (member_id, title, content, created_at) VALUES (?, '제목', '본문', ?)",
			memberId, Timestamp.from(EARLIER));
		return jdbc.queryForObject("SELECT MAX(id) FROM post WHERE member_id = ?", Long.class, memberId);
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}
}
