package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.support.DbTest;

/**
 * 게시글 목록 SQL을 실제 테이블로 확인한다 (MVP-C01, Issue #37·#38).
 */
@DbTest
class PostMapperTest {

	@Autowired
	private PostMapper postMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("댓글 3개 중 1개를 삭제한 글은 목록의 댓글 수가 2다")
	void listCountsOnlyLiveComments() {
		long author = insertMember("작성자");
		long postId = insertPost(author);
		insertComment(postId, author);
		insertComment(postId, author);
		long deleted = insertComment(postId, author);
		jdbc.update("UPDATE comment SET deleted_at = NOW(6) WHERE id = ?", deleted);

		assertThat(postMapper.findPosts(0, 100)).filteredOn(row -> row.getId() == postId)
			.singleElement()
			.extracting(PostRow::getCommentCount)
			.isEqualTo(2);
	}

	private long insertComment(long postId, long memberId) {
		jdbc.update("INSERT INTO comment(post_id, member_id, content) VALUES (?, ?, '댓글')", postId, memberId);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private long insertPost(long memberId) {
		// 로컬 DB에 글이 많아도 첫 페이지에 오도록 먼 미래 시각으로 넣는다
		jdbc.update("INSERT INTO post(member_id, title, content, created_at) VALUES (?, '목록 테스트 글', '내용', "
			+ "'2099-01-01 00:00:00')", memberId);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
