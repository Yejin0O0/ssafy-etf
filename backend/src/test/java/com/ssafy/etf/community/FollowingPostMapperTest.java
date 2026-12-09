package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.member.FollowMapper;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.support.DbTest;

/**
 * 커뮤니티 팔로잉 탭의 글 목록을 실제 테이블로 확인한다 (MVP-C20, Issue #64).
 */
@DbTest
class FollowingPostMapperTest {

	private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

	@Autowired
	private PostMapper postMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private FollowMapper followMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("A가 B, C를 팔로우하면 B와 C의 글만 최신순으로 보이고 D의 글은 없다")
	void followingPostsNewestFirst() {
		long memberA = insertMember("팔로잉A");
		long memberB = insertMember("팔로잉B");
		long memberC = insertMember("팔로잉C");
		long memberD = insertMember("팔로잉D");
		followMapper.insertFollow(memberA, memberB, NOW);
		followMapper.insertFollow(memberA, memberC, NOW);
		insertPost(memberB, "B 첫 글", "2026-12-08 01:00:00");
		insertPost(memberD, "D 글", "2026-12-08 02:00:00");
		insertPost(memberC, "C 글", "2026-12-08 03:00:00");
		insertPost(memberB, "B 둘째 글", "2026-12-08 04:00:00");
		insertPost(memberA, "A 자기 글", "2026-12-08 05:00:00");

		assertThat(postMapper.findFollowingPosts(memberA, 0, 10)).extracting(PostRow::getTitle)
			.containsExactly("B 둘째 글", "C 글", "B 첫 글");
		assertThat(postMapper.countFollowingPosts(memberA)).isEqualTo(3);
		assertThat(postMapper.countFollowings(memberA)).isEqualTo(2);
	}

	@Test
	@DisplayName("B가 글을 삭제하면 팔로잉 탭에서 빠진다")
	void excludesDeletedPosts() {
		long memberA = insertMember("팔로잉A");
		long memberB = insertMember("팔로잉B");
		followMapper.insertFollow(memberA, memberB, NOW);
		insertPost(memberB, "남는 글", "2026-12-08 01:00:00");
		insertPost(memberB, "삭제한 글", "2026-12-08 02:00:00");
		jdbc.update("UPDATE post SET deleted_at = NOW() WHERE title = '삭제한 글' AND member_id = ?", memberB);

		assertThat(postMapper.findFollowingPosts(memberA, 0, 10)).extracting(PostRow::getTitle)
			.containsExactly("남는 글");
		assertThat(postMapper.countFollowingPosts(memberA)).isOne();
	}

	@Test
	@DisplayName("A가 B를 언팔로우하면 B의 예전 글도 바로 빠진다")
	void excludesUnfollowedMemberPosts() {
		long memberA = insertMember("팔로잉A");
		long memberB = insertMember("팔로잉B");
		followMapper.insertFollow(memberA, memberB, NOW);
		insertPost(memberB, "예전 글", "2026-12-01 00:00:00");
		assertThat(postMapper.countFollowingPosts(memberA)).isOne();

		followMapper.deleteFollow(memberA, memberB);

		assertThat(postMapper.findFollowingPosts(memberA, 0, 10)).isEmpty();
		assertThat(postMapper.countFollowingPosts(memberA)).isZero();
		assertThat(postMapper.countFollowings(memberA)).isZero();
	}

	@Test
	@DisplayName("B가 탈퇴하면 B의 글은 전체 목록에 탈퇴한 회원으로 남지만 팔로잉 탭에서는 빠진다")
	void excludesWithdrawnMemberPosts() {
		long memberA = insertMember("팔로잉A");
		long memberB = insertMember("팔로잉B");
		followMapper.insertFollow(memberA, memberB, NOW);
		insertPost(memberB, "탈퇴 전 글", "2099-01-01 00:00:00");

		jdbc.update("DELETE FROM member WHERE id = ?", memberB);
		// 탈퇴하면 B를 향한 follow 행이 FK의 ON DELETE CASCADE로 지워진다(MVP-A06).
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow WHERE followee_id = ?", Long.class, memberB))
			.isZero();
		// MyBatis 1차 캐시를 비우도록 기존 Mapper 쓰기를 거친다. 지울 행은 이미 없다.
		followMapper.deleteFollow(memberA, memberB);

		assertThat(postMapper.findFollowingPosts(memberA, 0, 10)).isEmpty();
		assertThat(postMapper.countFollowings(memberA)).isZero();
		assertThat(postMapper.findPosts(0, 10)).filteredOn(row -> "탈퇴 전 글".equals(row.getTitle()))
			.singleElement()
			.extracting(PostRow::getAuthorNickname)
			.isNull();
	}

	@Test
	@DisplayName("팔로잉 탭 글이 11개면 1페이지 10개, 2페이지 1개다")
	void followingPostPagination() {
		long memberA = insertMember("팔로잉A");
		long memberB = insertMember("팔로잉B");
		followMapper.insertFollow(memberA, memberB, NOW);
		for (int i = 0; i < 11; i++) {
			insertPost(memberB, "팔로잉글" + i, "2026-12-08 00:00:00");
		}

		assertThat(postMapper.countFollowingPosts(memberA)).isEqualTo(11);
		assertThat(postMapper.findFollowingPosts(memberA, 0, 10)).hasSize(10)
			.first().extracting(PostRow::getTitle).isEqualTo("팔로잉글10");
		assertThat(postMapper.findFollowingPosts(memberA, 10, 10)).extracting(PostRow::getTitle)
			.containsExactly("팔로잉글0");
	}

	private void insertPost(long memberId, String title, String createdAt) {
		jdbc.update("INSERT INTO post(member_id, title, content, created_at) VALUES (?, ?, '내용', ?)", memberId,
			title, createdAt);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
