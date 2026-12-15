package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.riskprofile.RiskProfileResultMapper;
import com.ssafy.etf.riskprofile.RiskProfileScore;
import com.ssafy.etf.support.DbTest;

/**
 * 댓글 목록을 실제 테이블로 확인한다 (MVP-C06, Issue #68).
 */
@DbTest
class CommentMapperTest {

	@Autowired
	private CommentMapper commentMapper;
	@Autowired
	private PostMapper postMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private RiskProfileResultMapper riskProfileResultMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("댓글은 작성 시각 오름차순이고 작성 시각이 같으면 ID 오름차순이다")
	void commentsOldestFirstThenIdAscending() {
		long author = insertMember("댓글작성자");
		long postId = insertPost(author);
		long late = insertComment(postId, author, "늦은 댓글", "2026-12-08 03:00:00");
		long sameFirst = insertComment(postId, author, "같은 시각 1", "2026-12-08 02:00:00");
		long sameSecond = insertComment(postId, author, "같은 시각 2", "2026-12-08 02:00:00");
		long early = insertComment(postId, author, "이른 댓글", "2026-12-08 01:00:00");

		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId)
			.containsExactly(early, sameFirst, sameSecond, late);
	}

	@Test
	@DisplayName("댓글 행에 본문·작성자 ID·닉네임·작성일·수정일이 담긴다")
	void commentRowFields() {
		long author = insertMember("댓글작성자");
		long postId = insertPost(author);
		long commentId = insertComment(postId, author, "첫 줄\n<b>둘째 줄</b>", "2026-12-08 01:00:00");
		jdbc.update("UPDATE comment SET updated_at = '2026-12-08 02:00:00' WHERE id = ?", commentId);

		assertThat(commentMapper.findComments(postId)).singleElement().satisfies(row -> {
			assertThat(row.getContent()).isEqualTo("첫 줄\n<b>둘째 줄</b>");
			assertThat(row.getMemberId()).isEqualTo(author);
			assertThat(row.getAuthorNickname()).isEqualTo("댓글작성자");
			assertThat(row.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 1, 0));
			assertThat(row.getUpdatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 2, 0));
		});
	}

	@Test
	@DisplayName("탈퇴한 회원의 댓글은 남고 작성자 ID와 닉네임이 null이다")
	void withdrawnAuthorCommentRemains() {
		long postAuthor = insertMember("글작성자");
		long withdrawn = insertMember("탈퇴예정");
		long postId = insertPost(postAuthor);
		insertComment(postId, withdrawn, "탈퇴 전 댓글", "2026-12-08 01:00:00");

		saveResult(withdrawn, "D-T-G");

		jdbc.update("DELETE FROM member WHERE id = ?", withdrawn);

		assertThat(commentMapper.findComments(postId)).singleElement().satisfies(row -> {
			assertThat(row.getContent()).isEqualTo("탈퇴 전 댓글");
			assertThat(row.getMemberId()).isNull();
			assertThat(row.getAuthorNickname()).isNull();
			assertThat(row.getCharacterType()).isNull();
		});
	}

	@Test
	@DisplayName("댓글 작성자 캐릭터는 회원의 투자 성향 유형이고 결과가 없는 회원은 null이다")
	void commentCharacterType() {
		long tested = insertMember("결과있음");
		long untested = insertMember("결과없음");
		saveResult(tested, "S-T-I");
		long postId = insertPost(tested);
		long testedComment = insertComment(postId, tested, "결과 있는 댓글", "2026-12-08 01:00:00");
		long untestedComment = insertComment(postId, untested, "결과 없는 댓글", "2026-12-08 02:00:00");

		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getCharacterType)
			.containsExactly("S-T-I", null);
		assertThat(commentMapper.findComment(testedComment)).get().extracting(CommentRow::getCharacterType)
			.isEqualTo("S-T-I");
		assertThat(commentMapper.findComment(untestedComment)).get().extracting(CommentRow::getCharacterType)
			.isNull();
	}

	@Test
	@DisplayName("삭제된 댓글은 목록에서 빠지고 글 상세 댓글 수에도 포함되지 않는다")
	void excludesDeletedComments() {
		long author = insertMember("댓글작성자");
		long postId = insertPost(author);
		long kept = insertComment(postId, author, "남는 댓글", "2026-12-08 01:00:00");
		long deleted = insertComment(postId, author, "지운 댓글", "2026-12-08 02:00:00");
		jdbc.update("UPDATE comment SET deleted_at = NOW(6) WHERE id = ?", deleted);

		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId).containsExactly(kept);
		assertThat(postMapper.findPostById(postId)).get().extracting(PostDetailRow::getCommentCount)
			.isEqualTo(1);
	}

	@Test
	@DisplayName("삭제된 글의 댓글은 목록에 나오지 않고 그 글은 존재하지 않는 것으로 본다")
	void excludesCommentsOfDeletedPost() {
		long author = insertMember("댓글작성자");
		long postId = insertPost(author);
		insertComment(postId, author, "글과 함께 숨는 댓글", "2026-12-08 01:00:00");

		jdbc.update("UPDATE post SET deleted_at = NOW(6) WHERE id = ?", postId);

		assertThat(postMapper.existsPost(postId)).isFalse();
		assertThat(commentMapper.findComments(postId)).isEmpty();
	}

	@Test
	@DisplayName("없는 글은 존재하지 않는 것으로 본다")
	void missingPostDoesNotExist() {
		assertThat(postMapper.existsPost(Long.MAX_VALUE)).isFalse();
	}

	@Test
	@DisplayName("다른 글의 댓글은 섞이지 않는다")
	void onlyCommentsOfThePost() {
		long author = insertMember("댓글작성자");
		long postId = insertPost(author);
		long otherPostId = insertPost(author);
		long mine = insertComment(postId, author, "이 글 댓글", "2026-12-08 01:00:00");
		insertComment(otherPostId, author, "다른 글 댓글", "2026-12-08 01:00:00");

		assertThat(commentMapper.findComments(postId)).extracting(CommentRow::getId).containsExactly(mine);
		assertThat(postMapper.existsPost(postId)).isTrue();
	}

	private void saveResult(long memberId, String profileType) {
		RiskProfileScore score = new RiskProfileScore(profileType, "1년 안", "반도체", 4, List.of());
		riskProfileResultMapper.upsertMemberResult(memberId, score, "{}", 1, LocalDateTime.of(2026, 12, 8, 0, 0));
	}

	private long insertComment(long postId, long memberId, String content, String createdAt) {
		jdbc.update("INSERT INTO comment(post_id, member_id, content, created_at) VALUES (?, ?, ?, ?)", postId,
			memberId, content, createdAt);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private long insertPost(long memberId) {
		jdbc.update("INSERT INTO post(member_id, title, content) VALUES (?, '댓글 테스트 글', '내용')", memberId);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
