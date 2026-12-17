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
 * 게시글 목록·상세의 작성자 캐릭터, ETF 태그 상장폐지 표시, 댓글 수를 실제 테이블로 확인한다
 * (MVP-C01·C02·C10, Issue #18·#37·#38).
 */
@DbTest
class PostMapperTest {

	@Autowired
	private PostMapper postMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private RiskProfileResultMapper riskProfileResultMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("글 목록의 작성자 캐릭터는 회원의 투자 성향 유형이고 결과가 없는 회원은 null이다")
	void listCharacterTypeFromCurrentResult() {
		long tested = insertMember("결과있음");
		long untested = insertMember("결과없음");
		saveResult(tested, "S-M-I");
		long testedPost = insertPost(tested, null);
		long untestedPost = insertPost(untested, null);

		assertThat(postMapper.findPosts(0, 10)).filteredOn(row -> row.getId() == testedPost).singleElement()
			.extracting(PostRow::getCharacterType).isEqualTo("S-M-I");
		assertThat(postMapper.findPosts(0, 10)).filteredOn(row -> row.getId() == untestedPost).singleElement()
			.extracting(PostRow::getCharacterType).isNull();
	}

	@Test
	@DisplayName("테스트를 다시 해 유형이 바뀌면 예전 글의 작성자 캐릭터도 새 유형이다")
	void listCharacterTypeFollowsRetake() {
		long author = insertMember("재응시");
		saveResult(author, "S-M-I");
		long postId = insertPost(author, null);
		assertThat(characterTypeInList(postId)).isEqualTo("S-M-I");

		saveResult(author, "D-T-G");

		assertThat(characterTypeInList(postId)).isEqualTo("D-T-G");
	}

	@Test
	@DisplayName("글 상세의 작성자 캐릭터는 회원의 투자 성향 유형이다")
	void detailCharacterType() {
		long author = insertMember("상세작성자");
		saveResult(author, "D-M-I");
		long postId = insertPost(author, null);

		assertThat(postMapper.findPostById(postId)).get().extracting(PostDetailRow::getCharacterType)
			.isEqualTo("D-M-I");
	}

	@Test
	@DisplayName("탈퇴한 작성자의 글은 남고 작성자 캐릭터가 null이다")
	void withdrawnAuthorHasNoCharacter() {
		long author = insertMember("탈퇴예정");
		saveResult(author, "S-T-G");
		long postId = insertPost(author, null);
		jdbc.update("DELETE FROM member WHERE id = ?", author);

		assertThat(postMapper.findPostById(postId)).get().satisfies(row -> {
			assertThat(row.getMemberId()).isNull();
			assertThat(row.getCharacterType()).isNull();
		});
	}

	@Test
	@DisplayName("글 목록 행에 작성자 회원 ID가 담기고 탈퇴하면 null이다 (MVP-C10)")
	void listAuthorMemberId() {
		long author = insertMember("목록작성자");
		long withdrawn = insertMember("탈퇴예정");
		long postId = insertPost(author, null);
		long withdrawnPost = insertPost(withdrawn, null);
		jdbc.update("DELETE FROM member WHERE id = ?", withdrawn);

		List<PostRow> rows = postMapper.findPosts(0, 10);

		assertThat(rows).filteredOn(row -> row.getId() == postId).singleElement()
			.extracting(PostRow::getMemberId).isEqualTo(author);
		assertThat(rows).filteredOn(row -> row.getId() == withdrawnPost).singleElement()
			.extracting(PostRow::getMemberId).isNull();
	}

	@Test
	@DisplayName("글 목록의 ETF 태그는 상장폐지면 true, 상장이면 false, 태그가 없으면 null이다 (글 상세와 같다)")
	void listEtfIsDelisted() {
		long author = insertMember("태그작성자");
		insertEtf("T18DEL", "DELISTED");
		insertEtf("T18LST", "LISTED");
		long delisted = insertPost(author, "T18DEL");
		long listed = insertPost(author, "T18LST");
		long untagged = insertPost(author, null);

		List<PostRow> rows = postMapper.findPosts(0, 10);

		assertThat(rows).filteredOn(row -> row.getId() == delisted).singleElement()
			.extracting(PostRow::getEtfIsDelisted).isEqualTo(true);
		assertThat(rows).filteredOn(row -> row.getId() == listed).singleElement()
			.extracting(PostRow::getEtfIsDelisted).isEqualTo(false);
		assertThat(rows).filteredOn(row -> row.getId() == untagged).singleElement()
			.extracting(PostRow::getEtfIsDelisted).isNull();
		assertThat(postMapper.findPostById(delisted)).get().extracting(PostDetailRow::getEtfIsDelisted)
			.isEqualTo(true);
	}

	@Test
	@DisplayName("댓글 3개 중 1개를 삭제한 글은 목록의 댓글 수가 2다")
	void listCountsOnlyLiveComments() {
		long author = insertMember("작성자");
		long postId = insertPost(author, null);
		insertComment(postId, author);
		insertComment(postId, author);
		long deleted = insertComment(postId, author);
		jdbc.update("UPDATE comment SET deleted_at = NOW(6) WHERE id = ?", deleted);

		assertThat(postMapper.findPosts(0, 10)).filteredOn(row -> row.getId() == postId).singleElement()
			.extracting(PostRow::getCommentCount).isEqualTo(2);
	}

	private long insertComment(long postId, long memberId) {
		jdbc.update("INSERT INTO comment(post_id, member_id, content) VALUES (?, ?, '댓글')", postId, memberId);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private void insertEtf(String ticker, String listingStatus) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, ?, ?, NOW(6), NOW(6))", ticker, "테스트 ETF " + ticker, listingStatus);
	}

	private String characterTypeInList(long postId) {
		return postMapper.findPosts(0, 10).stream().filter(row -> row.getId() == postId).findFirst().orElseThrow()
			.getCharacterType();
	}

	private void saveResult(long memberId, String profileType) {
		RiskProfileScore score = new RiskProfileScore(profileType, "1년 안", "반도체", 4, List.of());
		riskProfileResultMapper.upsertMemberResult(memberId, score, "{}", 1, LocalDateTime.of(2026, 12, 8, 0, 0));
	}

	// 로컬 DB(TEST_DB=local)에 글이 있어도 첫 페이지에 오도록 먼 미래 시각으로 넣는다
	private long insertPost(long memberId, String etfTicker) {
		jdbc.update("INSERT INTO post(member_id, title, content, etf_ticker, created_at) "
			+ "VALUES (?, '목록 테스트 글', '내용', ?, '2099-01-01 00:00:00')", memberId, etfTicker);
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
