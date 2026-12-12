package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.interestetf.InterestEtfMapper;
import com.ssafy.etf.support.DbTest;

/** 유사도 점수 입력(관심 ETF, 임베딩) 조회 SQL을 실제 DB로 확인한다 (MVP-L04, ADR 0024, Issue #163). */
@DbTest
class SimilarityScoreMapperTest {
	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));
	private static final String MODEL = "text-embedding-3-small";

	@Autowired
	private EtfEmbeddingMapper embeddingMapper;
	@Autowired
	private InterestEtfMapper interestEtfMapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("상장폐지된 관심 ETF도 관심 ETF로 읽고, 보존한 마지막 임베딩으로 유사도 점수를 계산한다")
	void usesPreservedEmbeddingOfDelistedInterestEtf() {
		long memberId = member("폐지관심");
		etf("E91001", "DELISTED");
		etf("E91002", "LISTED");
		embedding("E91001", MODEL, 1f, 0f);
		embedding("E91002", MODEL, 1f, 0f);
		interest(memberId, "E91001");

		assertThat(interestEtfMapper.findTickers(memberId)).containsExactly("E91001");
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(embeddingMapper, MODEL, 2);
		index.reload();
		SimilarityScores result = new SimilarityScoreService(interestEtfMapper, index).calculate(memberId,
			List.of("E91002"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.REFLECTED);
		assertThat(result.scores().get("E91002").value()).isEqualByComparingTo("1");
	}

	@Test
	@DisplayName("지금 쓰는 모델의 임베딩만 읽는다. 모델이 다른 벡터끼리는 비교하지 않는다")
	void readsOnlyCurrentModelVectors() {
		etf("E91003", "LISTED");
		etf("E91004", "LISTED");
		embedding("E91003", MODEL, 1f, 0f);
		embedding("E91004", "other-model", 1f, 0f);

		assertThat(embeddingMapper.findVectors(MODEL)).extracting(EtfEmbeddingVectorRow::ticker)
			.contains("E91003")
			.doesNotContain("E91004");
	}

	@Test
	@DisplayName("관심 ETF는 그 회원의 것만 읽는다")
	void readsOnlyMembersInterestEtfs() {
		long memberId = member("내회원");
		long otherId = member("다른회원");
		etf("E91005", "LISTED");
		etf("E91006", "LISTED");
		interest(memberId, "E91005");
		interest(otherId, "E91006");

		assertThat(interestEtfMapper.findTickers(memberId)).containsExactly("E91005");
	}

	private long member(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, NOW, NOW, NOW);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void etf(String ticker, String status) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트 " + ticker, status, NOW, NOW);
	}

	private void embedding(String ticker, String model, float... vector) {
		embeddingMapper.upsert(new EtfEmbeddingRow(ticker, EtfEmbeddingVector.toBytes(vector), "텍스트 " + ticker,
			EtfEmbeddingText.hash("텍스트 " + ticker), model, LocalDateTime.of(2026, 12, 8, 13, 0)));
	}

	private void interest(long memberId, String ticker) {
		interestEtfMapper.insert(memberId, ticker, LocalDateTime.of(2026, 12, 8, 13, 0));
	}
}
