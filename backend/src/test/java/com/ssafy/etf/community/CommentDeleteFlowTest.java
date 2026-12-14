package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.ssafy.etf.etf.EtfSelection;
import com.ssafy.etf.global.config.ClockConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.support.DbTest;

/**
 * 댓글 삭제를 실제 테이블로 확인한다 (MVP-C09, MVP-C05~C09 공통, ERD 6절, Issue #198).
 */
@DbTest
@Import({PostService.class, CommentService.class, EtfSelection.class, ClockConfig.class})
class CommentDeleteFlowTest {

	@Autowired
	private PostService postService;
	@Autowired
	private CommentService commentService;
	@Autowired
	private PostMapper postMapper;
	@Autowired
	private CommentMapper commentMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	@DisplayName("작성자가 삭제한 댓글은 행이 남고 deleted_at만 채워지며 목록과 댓글 수에서 빠진다")
	void deletedCommentIsSoftDeletedAndHidden() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		long kept = insertComment(postId, author);
		long deleted = insertComment(postId, author);

		commentService.deleteComment(postId, deleted, author);

		assertThat(jdbc.queryForObject("SELECT deleted_at FROM comment WHERE id = ?", LocalDateTime.class, deleted))
			.isNotNull();
		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId).containsExactly(kept);
		assertThat(postMapper.findPostById(postId)).get().extracting(PostDetailRow::getCommentCount).isEqualTo(1);
	}

	@Test
	@DisplayName("이미 삭제한 댓글을 다시 삭제하면 COMMENT_NOT_FOUND다")
	void deletingTwiceIsCommentNotFound() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		long commentId = insertComment(postId, author);
		commentService.deleteComment(postId, commentId, author);

		assertThat(fails(() -> commentService.deleteComment(postId, commentId, author)).getErrorCode())
			.isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND);
	}

	@Test
	@DisplayName("다른 글의 댓글 ID로 삭제하면 COMMENT_NOT_FOUND이고 그 댓글은 남는다")
	void commentOfAnotherPostIsCommentNotFound() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		long otherPostId = insertPost(author);
		long otherComment = insertComment(otherPostId, author);

		assertThat(fails(() -> commentService.deleteComment(postId, otherComment, author)).getErrorCode())
			.isEqualTo(CommentErrorCode.COMMENT_NOT_FOUND);
		assertThat(commentMapper.findComments(otherPostId)).extracting(CommentRow::getId).containsExactly(otherComment);
	}

	@Test
	@DisplayName("작성자가 탈퇴한 댓글은 어느 회원이 삭제해도 FORBIDDEN이고 댓글이 남는다")
	void withdrawnMembersCommentCannotBeDeleted() {
		long author = insertMember("탈퇴할회원");
		long other = insertMember("다른회원");
		long postId = insertPost(other);
		long commentId = insertComment(postId, author);
		jdbc.update("DELETE FROM member WHERE id = ?", author);

		assertThat(fails(() -> commentService.deleteComment(postId, commentId, other)).getErrorCode())
			.isEqualTo(CommonErrorCode.FORBIDDEN);
		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId).containsExactly(commentId);
	}

	@Test
	@DisplayName("운영자도 남의 댓글을 삭제하면 FORBIDDEN이고 댓글이 남는다")
	void adminCannotDeleteOthersComment() {
		long author = insertMember("작성자");
		long admin = insertMember("운영자", MemberRole.ADMIN);
		long postId = insertPost(author);
		long commentId = insertComment(postId, author);

		assertThat(fails(() -> commentService.deleteComment(postId, commentId, admin)).getErrorCode())
			.isEqualTo(CommonErrorCode.FORBIDDEN);
		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId).containsExactly(commentId);
	}

	@Test
	@DisplayName("삭제된 글의 본인 댓글을 삭제하면 POST_NOT_FOUND이고 댓글 행은 그대로다")
	void commentOfDeletedPostIsPostNotFound() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		long commentId = insertComment(postId, author);
		postService.deletePost(postId, author);

		assertThat(fails(() -> commentService.deleteComment(postId, commentId, author)).getErrorCode())
			.isEqualTo(PostErrorCode.POST_NOT_FOUND);
		assertThat(jdbc.queryForObject("SELECT deleted_at FROM comment WHERE id = ?", LocalDateTime.class, commentId))
			.isNull();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("글 삭제가 글 행을 잡은 동안 댓글 삭제는 기다렸다가 POST_NOT_FOUND이고 그 글의 댓글은 다시 보이지 않는다")
	void commentDeleteWaitsForPostDeleteAndSeesDeletedPost() throws Exception {
		long author = insertMember("동시작성자");
		long postId = insertPost(author);
		long commentId = insertComment(postId, author);
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		JdbcTemplate committed = new JdbcTemplate(dataSource);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			CountDownLatch deleted = new CountDownLatch(1);
			CountDownLatch commentDeleteWaiting = new CountDownLatch(1);
			Future<?> postDelete = executor.submit(() -> tx.executeWithoutResult(status -> {
				postService.deletePost(postId, author);
				deleted.countDown();
				// 댓글 삭제가 글 행 잠금에서 실제로 기다리는 것을 본 뒤에 커밋한다
				await(commentDeleteWaiting);
			}));
			assertThat(deleted.await(5, TimeUnit.SECONDS)).isTrue();

			// 댓글 삭제를 트랜잭션 하나에 넣어, 서비스가 쓰는 연결의 ID를 먼저 알아 둔다
			CompletableFuture<Long> commentDeleteConnection = new CompletableFuture<>();
			Future<BusinessException> commentDelete = executor.submit(() -> tx.execute(status -> {
				commentDeleteConnection.complete(committed.queryForObject("SELECT CONNECTION_ID()", Long.class));
				BusinessException failure = fails(() -> commentService.deleteComment(postId, commentId, author));
				// 서비스 예외로 이미 롤백 표시가 됐다. 커밋하지 않고 롤백으로 끝낸다
				status.setRollbackOnly();
				return failure;
			}));
			try {
				long connectionId = commentDeleteConnection.get(5, TimeUnit.SECONDS);
				// 잠금 없이 순서대로 실행되면 그 연결의 FOR SHARE 읽기가 머물지 않아 실패한다
				assertThat(waitsOnPostRowRead(committed, connectionId)).isTrue();
			} finally {
				commentDeleteWaiting.countDown();
			}

			postDelete.get(10, TimeUnit.SECONDS);
			assertThat(commentDelete.get(10, TimeUnit.SECONDS).getErrorCode()).isEqualTo(PostErrorCode.POST_NOT_FOUND);
			assertThat(committed.queryForObject("SELECT deleted_at FROM comment WHERE id = ?", LocalDateTime.class,
				commentId)).isNull();
			assertThat(commentMapper.findComments(postId)).isEmpty();
		} finally {
			executor.shutdownNow();
			committed.update("DELETE FROM comment WHERE post_id = ?", postId);
			committed.update("DELETE FROM post WHERE id = ?", postId);
			committed.update("DELETE FROM member WHERE id = ?", author);
		}
	}

	private static void await(CountDownLatch latch) {
		try {
			assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	/**
	 * 댓글 삭제 연결({@code connectionId})이 글 행 {@code FOR SHARE} 읽기에서 머물러 있으면(글 삭제의 잠금을 기다리면) true.
	 * 잠금 대기 표(performance_schema·INNODB_TRX)는 테스트 계정이 읽을 수 없어, 같은 계정이 볼 수 있는 PROCESSLIST에서
	 * 그 연결이 이 쿼리를 100ms 간격으로 세 번 연달아 실행 중인지로 판단한다. 기본키 한 행 읽기는 잠금이 없으면 바로 끝난다
	 */
	private static boolean waitsOnPostRowRead(JdbcTemplate committed, long connectionId) {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		int seen = 0;
		while (System.nanoTime() < deadline) {
			Integer running = committed.queryForObject("""
				SELECT COUNT(*)
				FROM information_schema.PROCESSLIST
				WHERE ID = ?
				  AND INFO LIKE '%FROM post%FOR SHARE%'
				""", Integer.class, connectionId);
			seen = running != null && running > 0 ? seen + 1 : 0;
			if (seen == 3) {
				return true;
			}
			sleep(100);
		}
		return false;
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private static BusinessException fails(Runnable action) {
		return catchThrowableOfType(BusinessException.class, action::run);
	}

	private long insertComment(long postId, long memberId) {
		return insertReturningId("INSERT INTO comment(post_id, member_id, content) VALUES (?, ?, '댓글')", postId,
			memberId);
	}

	private long insertPost(long memberId) {
		return insertReturningId("INSERT INTO post(member_id, title, content) VALUES (?, '댓글 삭제 테스트 글', '내용')",
			memberId);
	}

	/**
	 * INSERT와 같은 호출에서 생성된 키를 받는다. 트랜잭션 밖(동시성 테스트)에서는 호출마다 연결이 달라
	 * {@code LAST_INSERT_ID()}가 다른 연결의 값을 읽을 수 있다
	 */
	private long insertReturningId(String sql, long... params) {
		KeyHolder keyHolder = new GeneratedKeyHolder();
		jdbc.update(connection -> {
			PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
			for (int i = 0; i < params.length; i++) {
				statement.setLong(i + 1, params[i]);
			}
			return statement;
		}, keyHolder);
		return keyHolder.getKey().longValue();
	}

	private long insertMember(String nickname) {
		return insertMember(nickname, MemberRole.USER);
	}

	private long insertMember(String nickname, MemberRole role) {
		NewMemberRow row = new NewMemberRow(nickname, role, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
