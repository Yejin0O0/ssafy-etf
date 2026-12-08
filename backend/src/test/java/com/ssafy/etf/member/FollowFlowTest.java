package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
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
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 팔로우·언팔로우를 실제 테이블로 확인한다 (MVP-C18, MVP-A06, Issue #36).
 */
@DbTest
@Import({FollowService.class, FollowFlowTest.Config.class})
class FollowFlowTest {

	private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

	@Autowired
	private FollowService followService;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("A가 B를 팔로우하면 팔로우 상태와 1 늘어난 B의 팔로워 수를 받는다")
	void followsMember() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");
		followService.follow(insertMember("회원C"), memberB);

		FollowStatus status = followService.follow(memberA, memberB);

		assertThat(status).isEqualTo(new FollowStatus(true, 2));
	}

	@Test
	@DisplayName("같은 팔로우를 두 번 보내도 두 번째도 성공하고 행은 1개다")
	void followsIdempotently() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");

		followService.follow(memberA, memberB);
		FollowStatus second = followService.follow(memberA, memberB);

		assertThat(second).isEqualTo(new FollowStatus(true, 1));
		assertThat(countFollowRows(memberA, memberB)).isOne();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 팔로우를 동시에 보내도 둘 다 성공하고 행은 1개다")
	void followsConcurrentlyWithOneRow() throws Exception {
		long memberA = insertMember("동시A");
		long memberB = insertMember("동시B");
		int requests = 8;
		ExecutorService executor = Executors.newFixedThreadPool(requests);
		try {
			CountDownLatch ready = new CountDownLatch(requests);
			CountDownLatch start = new CountDownLatch(1);
			List<Future<FollowStatus>> results = new ArrayList<>();
			for (int i = 0; i < requests; i++) {
				results.add(executor.submit(() -> {
					ready.countDown();
					start.await();
					return followService.follow(memberA, memberB);
				}));
			}
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			// 늦게 끝난 요청도 먼저 커밋된 팔로우를 세어 팔로워 수 1을 받는다
			for (Future<FollowStatus> result : results) {
				assertThat(result.get(10, TimeUnit.SECONDS)).isEqualTo(new FollowStatus(true, 1));
			}
			assertThat(countFollowRows(memberA, memberB)).isOne();
		} finally {
			executor.shutdownNow();
			// 커밋된 회원을 지우면 팔로우도 CASCADE로 지워진다
			new JdbcTemplate(dataSource).update("DELETE FROM member WHERE id IN (?, ?)", memberA, memberB);
		}
	}

	@Test
	@DisplayName("팔로우하지 않은 회원을 언팔로우해도 성공하고 팔로우 상태는 false다")
	void unfollowsWithoutFollow() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");
		followService.follow(insertMember("회원C"), memberB);

		FollowStatus status = followService.unfollow(memberA, memberB);

		assertThat(status).isEqualTo(new FollowStatus(false, 1));
	}

	@Test
	@DisplayName("팔로우한 회원을 언팔로우하면 행을 지우고 줄어든 팔로워 수를 받는다")
	void unfollowsMember() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");
		followService.follow(memberA, memberB);

		FollowStatus status = followService.unfollow(memberA, memberB);

		assertThat(status).isEqualTo(new FollowStatus(false, 0));
		assertThat(countFollowRows(memberA, memberB)).isZero();
	}

	@Test
	@DisplayName("자기 자신을 팔로우하면 FOLLOW_SELF_NOT_ALLOWED이고 행이 생기지 않는다")
	void rejectsSelfFollow() {
		long memberA = insertMember("회원A");

		assertThat(fails(() -> followService.follow(memberA, memberA)).getErrorCode())
			.isEqualTo(MemberErrorCode.FOLLOW_SELF_NOT_ALLOWED);
		assertThat(countFollowRows(memberA, memberA)).isZero();
	}

	@Test
	@DisplayName("없는 회원을 팔로우하면 MEMBER_NOT_FOUND다")
	void rejectsMissingFollowee() {
		long memberA = insertMember("회원A");

		assertThat(fails(() -> followService.follow(memberA, Long.MAX_VALUE)).getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
	}

	@Test
	@DisplayName("B가 탈퇴하면 A→B, B→A가 지워지고, 탈퇴한 B를 팔로우하면 MEMBER_NOT_FOUND, 언팔로우하면 성공이다")
	void followsOfWithdrawnMemberAreGone() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");
		followService.follow(memberA, memberB);
		followService.follow(memberB, memberA);

		new JdbcTemplate(dataSource).update("DELETE FROM member WHERE id = ?", memberB);

		assertThat(countFollowRows(memberA, memberB) + countFollowRows(memberB, memberA)).isZero();
		assertThat(fails(() -> followService.follow(memberA, memberB)).getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		assertThat(followService.unfollow(memberA, memberB)).isEqualTo(new FollowStatus(false, 0));
	}

	private static BusinessException fails(Runnable call) {
		return catchThrowableOfType(BusinessException.class, call::run);
	}

	private int countFollowRows(long followerId, long followeeId) {
		return new JdbcTemplate(dataSource).queryForObject(
			"SELECT COUNT(*) FROM follow WHERE follower_id = ? AND followee_id = ?", Integer.class, followerId,
			followeeId);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", NOW);
		memberMapper.insertMember(row);
		return row.getId();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}
	}
}
