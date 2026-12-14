package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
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
 * 게시글 삭제를 실제 테이블로 확인한다 (MVP-C05, MVP-C05~C09 공통, ERD 6절, Issue #200).
 */
@DbTest
@Import({PostService.class, CommentService.class, EtfSelection.class, ClockConfig.class})
class PostDeleteFlowTest {

	@Autowired
	private PostService postService;
	@Autowired
	private CommentService commentService;
	@Autowired
	private PostMapper postMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	@DisplayName("삭제한 글은 목록·팔로잉 탭·회원 글 목록·상세에서 빠진다")
	void deletedPostIsHiddenEverywhere() {
		long author = insertMember("작성자");
		long follower = insertMember("팔로워");
		jdbc.update("INSERT INTO follow(follower_id, followee_id, created_at) VALUES (?, ?, UTC_TIMESTAMP(6))",
			follower, author);
		long postId = insertPost(author);

		postService.deletePost(postId, author);

		assertThat(postMapper.findPosts(0, 100)).extracting(PostRow::getId).doesNotContain(postId);
		assertThat(postMapper.findFollowingPosts(follower, 0, 100)).isEmpty();
		assertThat(postMapper.findMemberPosts(author, 0, 100)).isEmpty();
		assertThat(postMapper.countMemberPosts(author)).isZero();
		assertThat(postMapper.findPostById(postId)).isEmpty();
		assertThat(fails(() -> postService.getPostDetail(postId, author)).getErrorCode())
			.isEqualTo(PostErrorCode.POST_NOT_FOUND);
	}

	@Test
	@DisplayName("이미 삭제한 글을 다시 삭제하면 POST_NOT_FOUND다")
	void deletingTwiceIsNotFound() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		postService.deletePost(postId, author);

		assertThat(fails(() -> postService.deletePost(postId, author)).getErrorCode())
			.isEqualTo(PostErrorCode.POST_NOT_FOUND);
	}

	@Test
	@DisplayName("삭제한 글의 댓글 목록은 POST_NOT_FOUND이고 댓글 행은 지우지 않는다")
	void deletedPostHidesCommentsWithoutDeletingRows() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		long commentId = insertComment(postId, author);

		postService.deletePost(postId, author);

		assertThat(fails(() -> commentService.getComments(postId, author)).getErrorCode())
			.isEqualTo(PostErrorCode.POST_NOT_FOUND);
		assertThat(jdbc.queryForObject("SELECT deleted_at FROM comment WHERE id = ?", LocalDateTime.class, commentId))
			.isNull();
	}

	@Test
	@DisplayName("작성자가 탈퇴한 글은 어느 회원이 삭제해도 FORBIDDEN이고 글이 남는다")
	void withdrawnMembersPostCannotBeDeleted() {
		long author = insertMember("탈퇴할회원");
		long other = insertMember("다른회원");
		long postId = insertPost(author);
		jdbc.update("DELETE FROM member WHERE id = ?", author);

		assertThat(fails(() -> postService.deletePost(postId, other)).getErrorCode())
			.isEqualTo(CommonErrorCode.FORBIDDEN);
		assertThat(postMapper.findPostById(postId)).isPresent();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("글 삭제가 글 행을 잡은 동안 댓글 쓰기의 FOR SHARE 읽기는 기다렸다가 삭제된 상태를 본다")
	void commentWriteWaitsForDeleteAndSeesDeletedPost() throws Exception {
		long author = insertMember("동시작성자");
		long postId = insertPost(author);
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		JdbcTemplate committed = new JdbcTemplate(dataSource);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			CountDownLatch deleted = new CountDownLatch(1);
			CountDownLatch readStarted = new CountDownLatch(1);
			Future<?> delete = executor.submit(() -> tx.executeWithoutResult(status -> {
				postService.deletePost(postId, author);
				deleted.countDown();
				await(readStarted);
				// 댓글 쪽 읽기가 잠금에 걸릴 시간을 준 뒤 커밋한다
				sleep(300);
			}));
			assertThat(deleted.await(5, TimeUnit.SECONDS)).isTrue();

			// 댓글 작성·수정·삭제가 글을 확인하는 방식(ERD 6절)
			Future<LocalDateTime> commentWriteRead = executor.submit(() -> tx.execute(status -> {
				readStarted.countDown();
				return committed.queryForObject("SELECT deleted_at FROM post WHERE id = ? FOR SHARE",
					LocalDateTime.class, postId);
			}));

			delete.get(10, TimeUnit.SECONDS);
			assertThat(commentWriteRead.get(10, TimeUnit.SECONDS)).isNotNull();
		} finally {
			executor.shutdownNow();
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
		return insertReturningId("INSERT INTO post(member_id, title, content) VALUES (?, '삭제 테스트 글', '내용')", memberId);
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
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
