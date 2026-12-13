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
	@DisplayName("상장 ETF만 고를 수 있고 상장폐지·없는 종목코드는 고를 수 없다")
	void onlyListedEtfIsSelectable() {
		insertEtf("T95001", "LISTED");
		insertEtf("T95002", "DELISTED");

		assertThat(etfListMapper.existsListed("T95001")).isTrue();
		assertThat(etfListMapper.existsListed("T95002")).isFalse();
		assertThat(etfListMapper.existsListed("T95003")).isFalse();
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
