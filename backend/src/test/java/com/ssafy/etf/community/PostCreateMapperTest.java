package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.etf.EtfListMapper;
import com.ssafy.etf.member.MemberMapper;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.NewMemberRow;
import com.ssafy.etf.support.DbTest;

/**
 * 게시글 작성의 저장과 ETF 태그 확인을 실제 테이블로 확인한다 (MVP-C03, Issue #195).
 */
@DbTest
class PostCreateMapperTest {

	private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 13, 1, 2, 3, 456_789_000);

	@Autowired
	private PostMapper postMapper;
	@Autowired
	private EtfListMapper etfListMapper;
	@Autowired
	private MemberMapper memberMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("50자 제목(가49+😀)과 2,000자 본문을 줄바꿈·이모지 그대로 저장하고 만든 id를 채운다")
	void insertsMaxLengthPost() {
		long memberId = insertMember("작성자");
		String title = "가".repeat(49) + "😀";
		String content = "가".repeat(1000) + "\n" + "나".repeat(999);
		NewPostRow row = new NewPostRow(memberId, title, content, null, CREATED_AT);

		postMapper.insertPost(row);

		assertThat(row.getId()).isNotNull();
		PostDetailRow saved = postMapper.findPostById(row.getId()).orElseThrow();
		assertThat(saved.getTitle()).isEqualTo(title);
		assertThat(saved.getContent()).isEqualTo(content);
		assertThat(saved.getMemberId()).isEqualTo(memberId);
		assertThat(saved.getEtfTicker()).isNull();
		assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
	}

	@Test
	@DisplayName("댓글이 없는 새 글의 상세 댓글 수는 0이고, 삭제된 댓글은 세지 않는다")
	void detailCountsOnlyLiveComments() {
		long memberId = insertMember("작성자");
		NewPostRow row = new NewPostRow(memberId, "제목", "본문", null, CREATED_AT);
		postMapper.insertPost(row);

		assertThat(postMapper.findPostById(row.getId()).orElseThrow().getCommentCount()).isZero();

		jdbc.update("INSERT INTO comment (post_id, member_id, content, created_at) VALUES (?, ?, '댓글', NOW())",
			row.getId(), memberId);
		jdbc.update("INSERT INTO comment (post_id, member_id, content, created_at, deleted_at) "
			+ "VALUES (?, ?, '지운 댓글', NOW(), NOW())", row.getId(), memberId);
		// MyBatis 1차 캐시를 비우도록 쓰기를 한 번 거친다
		postMapper.insertPost(new NewPostRow(memberId, "다른 글", "본문", null, CREATED_AT));

		assertThat(postMapper.findPostById(row.getId()).orElseThrow().getCommentCount()).isOne();
	}

	@Test
	@DisplayName("상장 ETF만 고를 수 있고 상장폐지·없는 종목코드는 고를 수 없다")
	void onlyListedEtfIsSelectable() {
		insertEtf("T95001", "LISTED");
		insertEtf("T95002", "DELISTED");

		assertThat(etfListMapper.lockListed("T95001")).isTrue();
		assertThat(etfListMapper.lockListed("T95002")).isFalse();
		assertThat(etfListMapper.lockListed("T95003")).isFalse();
	}

	@Test
	@DisplayName("정확히 일치하는 ETF 종목코드만 고를 수 있다")
	void rejectsTickerVariants() {
		insertEtf("T95001", "LISTED");

		assertThat(etfListMapper.lockListed("T95001")).isTrue();
		assertThat(etfListMapper.lockListed("t95001")).isFalse();
		assertThat(etfListMapper.lockListed("T95001\u200B")).isFalse();
		assertThat(etfListMapper.lockListed("T95001 ")).isFalse();
	}

	@Test
	@DisplayName("ETF 태그 종목코드를 함께 저장한다")
	void insertsPostWithEtfTag() {
		long memberId = insertMember("작성자");
		insertEtf("T95001", "LISTED");
		NewPostRow row = new NewPostRow(memberId, "제목", "본문", "T95001", CREATED_AT);

		postMapper.insertPost(row);

		PostDetailRow saved = postMapper.findPostById(row.getId()).orElseThrow();
		assertThat(saved.getEtfTicker()).isEqualTo("T95001");
		assertThat(saved.getEtfIsDelisted()).isFalse();
	}

	private void insertEtf(String ticker, String listingStatus) {
		jdbc.update(
			"INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, NOW(), NOW())",
			ticker, "테스트ETF" + ticker, listingStatus);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", Instant.now());
		memberMapper.insertMember(row);
		return row.getId();
	}
}
