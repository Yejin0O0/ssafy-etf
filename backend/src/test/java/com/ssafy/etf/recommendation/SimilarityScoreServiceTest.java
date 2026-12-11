package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.interestetf.InterestEtfMapper;

/** 유사도 점수 계산 (MVP-L04·L05, Issue #163). 관심 ETF와 임베딩은 Mapper 대역으로 넣는다. */
class SimilarityScoreServiceTest {
	private static final long MEMBER_ID = 1L;
	private static final String MODEL = "text-embedding-3-small";

	private InterestEtfMapper interestEtfMapper;
	private EtfEmbeddingMapper embeddingMapper;
	private EtfEmbeddingIndex index;
	private SimilarityScoreService service;
	private final List<EtfEmbeddingVectorRow> stored = new ArrayList<>();

	@BeforeEach
	void setUp() {
		interestEtfMapper = mock(InterestEtfMapper.class);
		embeddingMapper = mock(EtfEmbeddingMapper.class);
		when(embeddingMapper.findVectors(MODEL)).thenReturn(stored);
		index = new EtfEmbeddingIndex(embeddingMapper, MODEL, 2);
		service = new SimilarityScoreService(interestEtfMapper, index);
	}

	@Test
	@DisplayName("관심 ETF가 1개면 그 관심 ETF와의 유사도 점수가 0~1로 나온다")
	void scoresAgainstSingleInterestEtf() {
		embedding("I00001", 1f, 0f);
		embedding("C00001", 0f, 1f);
		embedding("C00002", -1f, 0f);
		interests("I00001");

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001", "C00002"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.REFLECTED);
		assertThat(scoreOf(result, "C00001")).isEqualByComparingTo("0.5");
		assertThat(scoreOf(result, "C00002")).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("관심 ETF가 여러 개면 가장 가까운 관심 ETF 기준 점수를 쓴다")
	void usesClosestInterestEtf() {
		embedding("I00001", 1f, 0f);
		embedding("I00002", 0f, 1f);
		embedding("C00001", 0f, 2f);
		embedding("C00002", 3f, 4f);
		interests("I00001", "I00002");

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001", "C00002"));

		assertThat(scoreOf(result, "C00001")).isEqualByComparingTo("1");
		// I00002와 코사인 0.8 → 0.9 (I00001과는 0.6 → 0.8)
		assertThat(scoreOf(result, "C00002")).isCloseTo(new BigDecimal("0.9"), within(new BigDecimal("1e-6")));
		assertThat(result.scores().values()).allSatisfy(score -> assertThat(score.value()).isBetween(BigDecimal.ZERO,
			BigDecimal.ONE));
	}

	@Test
	@DisplayName("임베딩이 없는 후보 ETF는 0점이 아니라 결과에서 빠진다")
	void excludesCandidateWithoutEmbedding() {
		embedding("I00001", 1f, 0f);
		embedding("C00001", 1f, 0f);
		interests("I00001");

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001", "C99999"));

		assertThat(result.scores()).containsOnlyKeys("C00001");
	}

	@Test
	@DisplayName("임베딩이 없는 관심 ETF는 계산에서 빼고, 임베딩이 있는 관심 ETF로만 계산한다")
	void skipsInterestEtfWithoutEmbedding() {
		embedding("I00001", 0f, 1f);
		embedding("C00001", 1f, 0f);
		interests("I99999", "I00001");

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.REFLECTED);
		assertThat(scoreOf(result, "C00001")).isEqualByComparingTo("0.5");
	}

	@Test
	@DisplayName("관심 ETF의 임베딩이 하나도 없으면 점수 없이 관심 ETF 반영 대기 상태를 돌려준다")
	void returnsPendingWhenNoInterestEtfHasEmbedding() {
		embedding("C00001", 1f, 0f);
		interests("I99998", "I99999");

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
		assertThat(result.scores()).isEmpty();
	}

	@Test
	@DisplayName("관심 ETF가 없으면 유사도 점수를 계산하지 않는다")
	void returnsNoneWithoutInterestEtf() {
		embedding("C00001", 1f, 0f);
		interests();

		SimilarityScores result = service.calculate(MEMBER_ID, List.of("C00001"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.NO_INTEREST_ETF);
		assertThat(result.scores()).isEmpty();
	}

	private void embedding(String ticker, float... vector) {
		stored.add(new EtfEmbeddingVectorRow(ticker, EtfEmbeddingVector.toBytes(vector)));
		index.reload();
	}

	private void interests(String... tickers) {
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of(tickers));
	}

	private static BigDecimal scoreOf(SimilarityScores result, String ticker) {
		Map<String, SimilarityScore> scores = result.scores();
		assertThat(scores).containsKey(ticker);
		return scores.get(ticker).value();
	}
}
