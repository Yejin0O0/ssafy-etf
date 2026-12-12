package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.DistributionFrequency;

/**
 * 추천 점수 합산과 정렬 (MVP-L05, Issue #170). 후보와 점수는 docs/design/recommendation-example.md의 가상 사례다.
 */
class RecommendationRankingTest {

	/** S·M·I, 관심 분야 AI·기술. 조건은 위험 수준 4~6, 시장대표, 월·분기 분배, AI·기술 테마 네 개다 */
	private static final Optional<RecommendationRiskProfile> PROFILE = Optional.of(
		new RecommendationRiskProfile("S", "M", "I", "3년+", "AI·기술", 2));
	private static final Optional<RecommendationRiskProfile> NO_PROFILE = Optional.empty();

	/** 성향 4/4 */
	private static final RecommendationCandidate A = candidate("000001", "AI 알파", 4, DistributionFrequency.MONTHLY,
		List.of("AI·기술"), 300L);
	/** 성향 3/4 */
	private static final RecommendationCandidate B = candidate("000002", "AI 베타", 2, DistributionFrequency.QUARTERLY,
		List.of("AI·기술"), 200L);
	/** 성향 1/4 */
	private static final RecommendationCandidate C = candidate("000003", "글로벌 감마", 3,
		DistributionFrequency.SEMI_ANNUAL, List.of(), 100L);

	private static final SimilarityScores SIMILARITY = reflected(Map.of("000001", "0.60", "000002", "0.90", "000003",
		"0.80"));

	@Test
	@DisplayName("두 추천 요소가 모두 있으면 성향 점수와 유사도 점수를 0.5 : 0.5로 합산한다")
	void combinesProfileAndSimilarityScoresHalfAndHalf() {
		RecommendationRanking ranking = RecommendationRanking.rank(PROFILE, SIMILARITY, List.of(A, B, C));

		assertThat(ranking.hasRecommendationFactor()).isTrue();
		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000002", "000001", "000003");
		assertThat(ranking.scores()).extracting(RecommendationScore::value)
			.containsExactly(new BigDecimal("0.8250"), new BigDecimal("0.8000"), new BigDecimal("0.5250"));
	}

	@Test
	@DisplayName("관심 ETF가 없으면 성향 점수만으로 정렬한다")
	void ranksByProfileScoreWithoutInterestEtf() {
		RecommendationRanking ranking = RecommendationRanking.rank(PROFILE, SimilarityScores.noInterestEtf(),
			List.of(C, B, A));

		assertThat(ranking.hasRecommendationFactor()).isTrue();
		assertThat(ranking.similarityStatus()).isEqualTo(SimilarityStatus.NO_INTEREST_ETF);
		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000001", "000002", "000003");
		assertThat(ranking.scores()).extracting(RecommendationScore::value)
			.containsExactly(new BigDecimal("1.0000"), new BigDecimal("0.7500"), new BigDecimal("0.2500"));
	}

	@Test
	@DisplayName("테스트 결과가 없으면 유사도 점수만으로 정렬한다")
	void ranksBySimilarityScoreWithoutRiskProfileResult() {
		RecommendationRanking ranking = RecommendationRanking.rank(NO_PROFILE, SIMILARITY, List.of(A, B, C));

		assertThat(ranking.hasRecommendationFactor()).isTrue();
		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000002", "000003", "000001");
		assertThat(ranking.scores()).extracting(RecommendationScore::value)
			.containsExactly(new BigDecimal("0.9000"), new BigDecimal("0.8000"), new BigDecimal("0.6000"));
	}

	@Test
	@DisplayName("추천 요소가 없으면 추천 요소 없음과 빈 목록을 돌려준다")
	void returnsNoRecommendationFactorWithoutAnyFactor() {
		RecommendationRanking ranking = RecommendationRanking.rank(NO_PROFILE, SimilarityScores.noInterestEtf(),
			List.of(A, B, C));

		assertThat(ranking.hasRecommendationFactor()).isFalse();
		assertThat(ranking.scores()).isEmpty();
	}

	static RecommendationCandidate candidate(String ticker, String etfName, Integer riskLevel,
		DistributionFrequency frequency, List<String> themes, Long netAssets) {
		return new RecommendationCandidate(ticker, netAssets,
			new ProfileScoreEtf(etfName, riskLevel, true, themes, frequency));
	}

	static SimilarityScores reflected(Map<String, String> scores) {
		Map<String, SimilarityScore> values = new HashMap<>();
		scores.forEach((ticker, value) -> values.put(ticker, new SimilarityScore(new BigDecimal(value))));
		return new SimilarityScores(SimilarityStatus.REFLECTED, values);
	}
}
