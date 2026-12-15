package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.community.PostMapper;
import com.ssafy.etf.riskprofile.RiskProfileResultMapper;
import com.ssafy.etf.riskprofile.RiskProfileScore;
import com.ssafy.etf.support.DbTest;

@DbTest
class MemberPageMapperTest {

	@Autowired
	private MemberPageMapper memberPageMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private FollowMapper followMapper;
	@Autowired
	private PostMapper postMapper;
	@Autowired
	private RiskProfileResultMapper riskProfileResultMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("팔로워·팔로잉 수와 관계를 조회하고 탈퇴하면 없는 회원이다")
	void memberCountsAndWithdrawal() {
		long memberA = insertMember("테스트A");
		long memberB = insertMember("테스트B");
		followMapper.insertFollow(memberA, memberB, Instant.now());
		followMapper.insertFollow(memberB, memberA, Instant.now());
		assertThat(memberPageMapper.findMember(memberB)).hasValue(new MemberPageRow(memberB, "테스트B", null, 1, 1));
		assertThat(memberMapper.existsById(memberB)).isTrue();
		assertThat(memberPageMapper.isFollowing(memberA, memberB)).isTrue();
		assertThat(memberPageMapper.isFollowing(memberB, memberB)).isFalse();
		jdbc.update("DELETE FROM member WHERE id = ?", memberB);
		// MyBatis 1차 캐시를 비우도록 기존 Mapper 쓰기를 거친다.
		followMapper.deleteFollow(memberA, memberB);
		assertThat(memberPageMapper.findMember(memberB)).isEmpty();
		assertThat(memberMapper.existsById(memberB)).isFalse();
		assertThat(memberPageMapper.findMember(memberA).orElseThrow().followerCount()).isZero();
	}

	@Test
	@DisplayName("회원 글만 최신순·ID 역순 10개씩 조회하고 삭제 글과 다른 회원 글은 제외한다")
	void memberPostPagination() {
		long memberA = insertMember("테스트A");
		long memberB = insertMember("테스트B");
		for (int i = 0; i < 12; i++) {
			jdbc.update(
				"INSERT INTO post(member_id, title, content, created_at) VALUES (?, ?, '내용', '2026-12-08 00:00:00')",
				memberA,
				"테스트글" + i);
		}
		jdbc.update(
			"INSERT INTO post(member_id, title, content, created_at) VALUES (?, '다른 회원', '내용', '2026-12-09 00:00:00')",
			memberB);
		jdbc.update("UPDATE post SET deleted_at = NOW() WHERE title = '테스트글11' AND member_id = ?", memberA);
		assertThat(postMapper.countMemberPosts(memberA)).isEqualTo(11);
		assertThat(postMapper.findMemberPosts(memberA, 0, 10)).extracting(row -> row.getTitle())
			.containsExactly("테스트글10", "테스트글9", "테스트글8", "테스트글7", "테스트글6", "테스트글5", "테스트글4", "테스트글3", "테스트글2", "테스트글1");
		assertThat(postMapper.findMemberPosts(memberA, 10, 10)).extracting(row -> row.getTitle())
			.containsExactly("테스트글0");
		assertThat(postMapper.findMemberPosts(memberA, 20, 10)).isEmpty();
		assertThat(postMapper.findMemberPosts(memberA, 0, 10))
			.allSatisfy(row -> assertThat(row.getCommentCount()).isZero());
	}

	@Test
	@DisplayName("팔로워·팔로잉 목록은 팔로우 시각 최신순이고 같으면 회원 ID 역순이다")
	void followListNewestFirst() {
		long memberA = insertMember("테스트A");
		long memberB = insertMember("테스트B");
		long memberC = insertMember("테스트C");
		long memberD = insertMember("테스트D");
		Instant base = Instant.parse("2026-12-08T00:00:00Z");
		followMapper.insertFollow(memberA, memberB, base);
		followMapper.insertFollow(memberC, memberB, base.plusSeconds(60));
		followMapper.insertFollow(memberD, memberB, base);
		assertThat(memberPageMapper.findFollowers(memberB, 0, 20)).extracting(FollowMemberRow::nickname)
			.containsExactly("테스트C", "테스트D", "테스트A");
		followMapper.insertFollow(memberB, memberA, base);
		followMapper.insertFollow(memberB, memberC, base.plusSeconds(60));
		assertThat(memberPageMapper.findFollowings(memberB, 0, 20))
			.containsExactly(new FollowMemberRow(memberC, "테스트C", null), new FollowMemberRow(memberA, "테스트A", null));
	}

	@Test
	@DisplayName("팔로워 21명은 20명과 1명으로 나뉘고 탈퇴한 팔로워는 목록과 수에서 빠진다")
	void followerPaginationAndWithdrawal() {
		long memberB = insertMember("테스트B");
		Instant base = Instant.parse("2026-12-08T00:00:00Z");
		long first = 0;
		for (int i = 0; i < 21; i++) {
			long follower = insertMember("팔로워" + i);
			if (i == 0) {
				first = follower;
			}
			followMapper.insertFollow(follower, memberB, base.plusSeconds(i));
		}
		assertThat(followMapper.countFollowers(memberB)).isEqualTo(21);
		assertThat(memberPageMapper.findFollowers(memberB, 0, 20)).hasSize(20)
			.first().extracting(FollowMemberRow::nickname).isEqualTo("팔로워20");
		assertThat(memberPageMapper.findFollowers(memberB, 20, 20)).extracting(FollowMemberRow::nickname)
			.containsExactly("팔로워0");
		jdbc.update("DELETE FROM member WHERE id = ?", first);
		// MyBatis 1차 캐시를 비우도록 기존 Mapper 쓰기를 거친다.
		followMapper.deleteFollow(first, memberB);
		assertThat(followMapper.countFollowers(memberB)).isEqualTo(20);
		assertThat(memberPageMapper.findFollowers(memberB, 0, 20)).extracting(FollowMemberRow::nickname)
			.doesNotContain("팔로워0");
		assertThat(followMapper.countFollowings(memberB)).isZero();
	}

	@Test
	@DisplayName("회원 페이지와 팔로워·팔로잉 목록의 작성자 캐릭터는 회원의 투자 성향 유형이고 결과가 없으면 null이다")
	void profileTypeFromCurrentResult() {
		long tested = insertMember("결과있음");
		long untested = insertMember("결과없음");
		saveResult(tested, "D-M-G");
		Instant base = Instant.parse("2026-12-08T00:00:00Z");
		followMapper.insertFollow(tested, untested, base);
		followMapper.insertFollow(untested, tested, base);

		assertThat(memberPageMapper.findMember(tested)).get().extracting(MemberPageRow::profileType)
			.isEqualTo("D-M-G");
		assertThat(memberPageMapper.findMember(untested)).get().extracting(MemberPageRow::profileType).isNull();
		assertThat(memberPageMapper.findFollowers(untested, 0, 20)).extracting(FollowMemberRow::profileType)
			.containsExactly("D-M-G");
		assertThat(memberPageMapper.findFollowings(untested, 0, 20)).extracting(FollowMemberRow::profileType)
			.containsExactly("D-M-G");
		assertThat(memberPageMapper.findFollowers(tested, 0, 20)).extracting(FollowMemberRow::profileType)
			.containsExactly((String)null);
	}

	private void saveResult(long memberId, String profileType) {
		RiskProfileScore score = new RiskProfileScore(profileType, "1년 안", "반도체", 4, List.of());
		riskProfileResultMapper.upsertMemberResult(memberId, score, "{}", 1, LocalDateTime.of(2026, 12, 8, 0, 0));
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
