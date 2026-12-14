package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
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

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.DbTest;

/**
 * 댓글 수정을 실제 테이블로 확인한다: 본인 확인, 탈퇴 회원 댓글, 삭제된 글·댓글, 글 삭제와 겹칠 때 (MVP-C08·C09, C05~C09 공통, Issue #219).
 */
@DbTest
@Import({CommentService.class, CommentUpdateFlowTest.Config.class})
class CommentUpdateFlowTest {

	private static final Instant EARLIER = Instant.parse("2026-12-13T00:00:00Z");
	private static final Instant NOW = Instant.parse("2026-12-14T00:00:00Z");

	@Autowired
	private CommentService commentService;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("작성자가 고치면 본문과 수정 시각이 저장되고 목록에서도 고친 본문과 '(수정됨)' 시각이 보인다")
	void savesEditAndShowsItInList() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "수정작성자");
		long postId = insertPost(jdbc, memberId);
		long commentId = insertComment(jdbc, postId, memberId);

		CommentItem edited = commentService.updateComment(postId, commentId, memberId,
			new CommentUpdateRequest(" 고친\r\n댓글 "));

		assertThat(edited.content()).isEqualTo("고친\n댓글");
		assertThat(edited.updatedAt()).isEqualTo(OffsetDateTime.parse("2026-12-14T09:00:00+09:00"));
		assertThat(commentService.getComments(postId, memberId).items()).singleElement().satisfies(item -> {
			assertThat(item.content()).isEqualTo("고친\n댓글");
			assertThat(item.updatedAt()).isNotNull();
		});
	}

	@Test
	@DisplayName("다른 회원은 고칠 수 없고(FORBIDDEN) 본문은 그대로다")
	void otherMemberCannotEdit() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long authorId = insertMember(jdbc, "수정원작성자");
		long otherId = insertMember(jdbc, "수정다른회원");
		long postId = insertPost(jdbc, authorId);
		long commentId = insertComment(jdbc, postId, authorId);

		assertThatThrownBy(() -> commentService.updateComment(postId, commentId, otherId,
			new CommentUpdateRequest("남이 고침")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		assertThat(contentOf(jdbc, commentId)).isEqualTo("원래 댓글");
	}

	@Test
	@DisplayName("탈퇴한 회원의 댓글은 예전 작성자였던 회원 ID로도 고칠 수 없다(FORBIDDEN)")
	void withdrawnAuthorCommentCannotBeEdited() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "수정탈퇴회원");
		long postId = insertPost(jdbc, memberId);
		long commentId = insertComment(jdbc, postId, memberId);
		jdbc.update("UPDATE comment SET member_id = NULL WHERE id = ?", commentId);

		assertThatThrownBy(() -> commentService.updateComment(postId, commentId, memberId,
			new CommentUpdateRequest("고침")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		assertThat(contentOf(jdbc, commentId)).isEqualTo("원래 댓글");
	}

	@Test
	@DisplayName("삭제된 글의 댓글은 POST_NOT_FOUND, 삭제된 댓글과 다른 글의 댓글은 COMMENT_NOT_FOUND다")
	void rejectsDeletedPostAndMissingComment() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "수정없는댓글");
		long postId = insertPost(jdbc, memberId);
		long otherPostId = insertPost(jdbc, memberId);
		long deletedCommentId = insertComment(jdbc, postId, memberId);
		jdbc.update("UPDATE comment SET deleted_at = ? WHERE id = ?", Timestamp.from(EARLIER), deletedCommentId);
		long otherPostCommentId = insertComment(jdbc, otherPostId, memberId);

		assertThatThrownBy(() -> commentService.updateComment(postId, deletedCommentId, memberId,
			new CommentUpdateRequest("고침")))
			.isInstanceOf(CommentNotFoundException.class);
		assertThatThrownBy(() -> commentService.updateComment(postId, otherPostCommentId, memberId,
			new CommentUpdateRequest("고침")))
			.isInstanceOf(CommentNotFoundException.class);

		jdbc.update("UPDATE post SET deleted_at = ? WHERE id = ?", Timestamp.from(EARLIER), otherPostId);
		assertThatThrownBy(() -> commentService.updateComment(otherPostId, otherPostCommentId, memberId,
			new CommentUpdateRequest("고침")))
			.isInstanceOf(PostNotFoundException.class);
		assertThat(contentOf(jdbc, otherPostCommentId)).isEqualTo("원래 댓글");
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("글 삭제가 글 행을 잠근 동안 댓글 수정은 기다렸다가, 삭제가 커밋되면 고치지 않고 POST_NOT_FOUND다")
	void waitsForPostDeletionAndRejects() throws Exception {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "동시수정회원");
		long postId = insertPost(jdbc, memberId);
		long commentId = insertComment(jdbc, postId, memberId);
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

			Future<Object> update = executor.submit(() -> {
				try {
					return commentService.updateComment(postId, commentId, memberId,
						new CommentUpdateRequest("늦은 수정"));
				} catch (PostNotFoundException ex) {
					return ex;
				}
			});
			Thread.sleep(500);
			assertThat(update).isNotDone();
			deleting.commit();

			assertThat(update.get(10, TimeUnit.SECONDS)).isInstanceOf(PostNotFoundException.class);
			assertThat(contentOf(jdbc, commentId)).isEqualTo("원래 댓글");
		} finally {
			executor.shutdownNow();
			jdbc.update("DELETE FROM comment WHERE post_id = ?", postId);
			jdbc.update("DELETE FROM post WHERE id = ?", postId);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 댓글의 삭제가 댓글 행을 잠근 동안 수정은 기다렸다가, 삭제가 커밋되면 고치지 않고 COMMENT_NOT_FOUND다")
	void waitsForCommentDeletionAndRejects() throws Exception {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "수정삭제동시");
		long postId = insertPost(jdbc, memberId);
		long commentId = insertComment(jdbc, postId, memberId);
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try (Connection deleting = dataSource.getConnection()) {
			deleting.setAutoCommit(false);
			// 댓글 삭제와 같은 순서: 글 행을 FOR SHARE로 읽고 댓글 행을 FOR UPDATE로 잠가 소프트 삭제한다
			try (PreparedStatement post = deleting.prepareStatement(
				"SELECT id FROM post WHERE id = ? AND deleted_at IS NULL FOR SHARE")) {
				post.setLong(1, postId);
				try (ResultSet ignored = post.executeQuery()) {
					// 잠금만 잡는다
				}
			}
			try (PreparedStatement lock = deleting.prepareStatement(
				"SELECT id FROM comment WHERE id = ? AND post_id = ? AND deleted_at IS NULL FOR UPDATE")) {
				lock.setLong(1, commentId);
				lock.setLong(2, postId);
				try (ResultSet ignored = lock.executeQuery()) {
					// 잠금만 잡는다
				}
			}
			try (PreparedStatement delete = deleting.prepareStatement(
				"UPDATE comment SET deleted_at = UTC_TIMESTAMP(6) WHERE id = ?")) {
				delete.setLong(1, commentId);
				delete.executeUpdate();
			}

			Future<Object> update = executor.submit(() -> {
				try {
					return commentService.updateComment(postId, commentId, memberId,
						new CommentUpdateRequest("늦은 수정"));
				} catch (CommentNotFoundException ex) {
					return ex;
				}
			});
			Thread.sleep(500);
			assertThat(update).isNotDone();
			deleting.commit();

			assertThat(update.get(10, TimeUnit.SECONDS)).isInstanceOf(CommentNotFoundException.class);
			assertThat(contentOf(jdbc, commentId)).isEqualTo("원래 댓글");
			assertThat(jdbc.queryForObject("SELECT updated_at FROM comment WHERE id = ?", Timestamp.class, commentId))
				.isNull();
		} finally {
			executor.shutdownNow();
			jdbc.update("DELETE FROM comment WHERE post_id = ?", postId);
			jdbc.update("DELETE FROM post WHERE id = ?", postId);
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
		}
	}

	@Test
	@DisplayName("수정이 먼저 끝난 댓글도 그 뒤 글이 삭제되면 함께 숨겨진다")
	void hidesEditedCommentAfterPostDeletion() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		long memberId = insertMember(jdbc, "수정뒤삭제");
		long postId = insertPost(jdbc, memberId);
		long commentId = insertComment(jdbc, postId, memberId);
		commentService.updateComment(postId, commentId, memberId, new CommentUpdateRequest("고친 댓글"));

		jdbc.update("UPDATE post SET deleted_at = ? WHERE id = ?", Timestamp.from(NOW), postId);

		assertThatThrownBy(() -> commentService.getComments(postId, memberId))
			.isInstanceOf(PostNotFoundException.class);
		assertThat(jdbc.queryForObject(
			"SELECT COUNT(*) FROM comment c JOIN post p ON p.id = c.post_id AND p.deleted_at IS NULL "
				+ "WHERE c.post_id = ? AND c.deleted_at IS NULL",
			Integer.class, postId)).isZero();
	}

	private String contentOf(JdbcTemplate jdbc, long commentId) {
		return jdbc.queryForObject("SELECT content FROM comment WHERE id = ?", String.class, commentId);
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

	private long insertComment(JdbcTemplate jdbc, long postId, long memberId) {
		jdbc.update("INSERT INTO comment (post_id, member_id, content, created_at) VALUES (?, ?, '원래 댓글', ?)",
			postId, memberId, Timestamp.from(EARLIER));
		return jdbc.queryForObject("SELECT MAX(id) FROM comment WHERE post_id = ?", Long.class, postId);
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}
}
