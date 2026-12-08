package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * {@code follow} 테이블의 제약 (MVP-C18, MVP-A06, ERD 6절).
 */
@DbTest
class FollowMapperTest {

	private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

	@Autowired
	private FollowMapper followMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("같은 팔로우를 두 번 저장해도 오류 없이 행은 1개이고 처음 팔로우한 시각을 둔다")
	void keepsOneRowForSameFollow() {
		long follower = insertMember("팔로워");
		long followee = insertMember("팔로이");

		followMapper.insertFollow(follower, followee, NOW);
		followMapper.insertFollow(follower, followee, NOW.plusSeconds(60));

		assertThat(followMapper.countFollowers(followee)).isOne();
		assertThat(new JdbcTemplate(dataSource).queryForObject(
			"SELECT created_at FROM follow WHERE follower_id = ? AND followee_id = ?", Timestamp.class, follower,
			followee).toInstant()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("없는 회원을 팔로우하면 FK 위반이 예외로 올라온다(조용히 넘기지 않는다)")
	void raisesForeignKeyViolationForMissingFollowee() {
		long follower = insertMember("팔로워");

		assertThatThrownBy(() -> followMapper.insertFollow(follower, Long.MAX_VALUE, NOW))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(followMapper.countFollowings(follower)).isZero();
	}

	@Test
	@DisplayName("회원이 탈퇴하면 그 회원이 한 팔로우와 그 회원을 향한 팔로우가 함께 지워진다")
	void deletesFollowsOfWithdrawnMember() {
		long memberA = insertMember("회원A");
		long memberB = insertMember("회원B");
		followMapper.insertFollow(memberA, memberB, NOW);
		followMapper.insertFollow(memberB, memberA, NOW);
		// MyBatis 세션 캐시를 피하려고 지우기 전 상태는 JDBC로 본다
		assertThat(countRowsOf(memberA)).isEqualTo(2);

		new JdbcTemplate(dataSource).update("DELETE FROM member WHERE id = ?", memberB);

		assertThat(followMapper.countFollowings(memberA)).isZero();
		assertThat(followMapper.countFollowers(memberA)).isZero();
		assertThat(countRowsOf(memberB)).isZero();
	}

	@Test
	@DisplayName("언팔로우는 행을 지우고, 없는 행을 지워도 오류가 아니다")
	void deletesFollowRow() {
		long follower = insertMember("팔로워");
		long followee = insertMember("팔로이");
		followMapper.insertFollow(follower, followee, NOW);

		followMapper.deleteFollow(follower, followee);
		followMapper.deleteFollow(follower, followee);

		assertThat(followMapper.countFollowers(followee)).isZero();
	}

	@Test
	@DisplayName("회원 존재 여부를 ID로 확인한다")
	void checksMemberExists() {
		long member = insertMember("회원");

		assertThat(memberMapper.existsById(member)).isTrue();
		assertThat(memberMapper.existsById(Long.MAX_VALUE)).isFalse();
	}

	private int countRowsOf(long memberId) {
		return new JdbcTemplate(dataSource).queryForObject(
			"SELECT COUNT(*) FROM follow WHERE follower_id = ? OR followee_id = ?", Integer.class, memberId, memberId);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", NOW);
		memberMapper.insertMember(row);
		return row.getId();
	}
}
