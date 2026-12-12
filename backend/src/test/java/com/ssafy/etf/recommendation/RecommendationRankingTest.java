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

	@Test
	@DisplayName("성향·유사도 점수는 반올림하지 않고 최종 추천 점수만 소수 넷째 자리까지 HALF_UP으로 반올림한다")
	void roundsOnlyFinalRecommendationScoreHalfUp() {
		RecommendationCandidate etf = candidate("000001", "AI 알파", 4, DistributionFrequency.MONTHLY, List.of(), 1L);

		// 1/3과 0.33335를 각각 넷째 자리로 먼저 반올림하면 (0.3333 + 0.3334) ÷ 2 = 0.33335 → 0.3334가 된다
		RecommendationScore score = RecommendationScore.of(etf, new ProfileScore(1, 3),
			new SimilarityScore(new BigDecimal("0.33335")));

		assertThat(score.value()).isEqualTo(new BigDecimal("0.3333"));
		assertThat(RecommendationScore.of(etf, null, new SimilarityScore(new BigDecimal("0.12345"))).value())
			.isEqualTo(new BigDecimal("0.1235"));
	}

	@Test
	@DisplayName("나누어떨어지지 않는 성향 점수도 분수 그대로 합산해 마지막에만 반올림한다")
	void combinesNonTerminatingProfileScoreAsExactFraction() {
		RecommendationCandidate etf = candidate("000001", "AI 알파", 4, DistributionFrequency.MONTHLY, List.of(), 1L);

		// 2/3을 유효숫자 16자리로 먼저 나타내면 0.5 × 0.6666666666666667 + 0.5 × 0.3332333333333333 = 0.49995 → 0.5000이 된다
		RecommendationScore score = RecommendationScore.of(etf, new ProfileScore(2, 3),
			new SimilarityScore(new BigDecimal("0.3332333333333333")));

		assertThat(score.value()).isEqualTo(new BigDecimal("0.4999"));
	}

	@Test
	@DisplayName("반올림한 추천 점수가 같으면 순자산총액이 큰 순이고 결측은 실제 값 뒤에 놓인다")
	void breaksTieByNetAssetsWithMissingLast() {
		RecommendationCandidate smaller = candidate("000001", "알파", 4, null, List.of(), 100L);
		RecommendationCandidate missing = candidate("000000", "베타", 4, null, List.of(), null);
		RecommendationCandidate larger = candidate("000002", "감마", 4, null, List.of(), 200L);
		SimilarityScores similarity = reflected(Map.of("000001", "0.800044", "000000", "0.800044", "000002",
			"0.800041"));

		RecommendationRanking ranking = RecommendationRanking.rank(NO_PROFILE, similarity,
			List.of(smaller, missing, larger));

		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000002", "000001", "000000");
	}

	@Test
	@DisplayName("순자산총액도 같거나 모두 결측이면 종목코드 문자열 오름차순이다")
	void breaksTieByTickerWhenNetAssetsEqualOrMissing() {
		SimilarityScores similarity = reflected(Map.of("0000B0", "0.5", "000010", "0.5", "000009", "0.5", "000008",
			"0.5"));

		RecommendationRanking ranking = RecommendationRanking.rank(NO_PROFILE, similarity,
			List.of(candidate("0000B0", "a", 4, null, List.of(), 100L),
				candidate("000010", "b", 4, null, List.of(), 100L),
				candidate("000009", "c", 4, null, List.of(), null),
				candidate("000008", "d", 4, null, List.of(), null)));

		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000010", "0000B0", "000008", "000009");
	}

	@Test
	@DisplayName("관심 ETF 반영 대기면 테스트 결과가 있을 때 성향 점수만으로 정렬하고 반영 대기 상태를 남긴다")
	void ranksByProfileScoreWhenInterestEtfPending() {
		RecommendationRanking ranking = RecommendationRanking.rank(PROFILE, SimilarityScores.interestEtfPending(),
			List.of(C, A, B));

		assertThat(ranking.hasRecommendationFactor()).isTrue();
		assertThat(ranking.similarityStatus()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000001", "000002", "000003");
		assertThat(ranking.scores()).extracting(RecommendationScore::similarityScore).containsOnlyNulls();
	}

	@Test
	@DisplayName("관심 ETF 반영 대기이고 테스트 결과가 없으면 추천 요소 없음과 반영 대기 상태를 돌려준다")
	void returnsNoRecommendationFactorWhenInterestEtfPendingWithoutRiskProfileResult() {
		RecommendationRanking ranking = RecommendationRanking.rank(NO_PROFILE, SimilarityScores.interestEtfPending(),
			List.of(A, B, C));

		assertThat(ranking.hasRecommendationFactor()).isFalse();
		assertThat(ranking.similarityStatus()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
		assertThat(ranking.scores()).isEmpty();
	}

	@Test
	@DisplayName("점수 단계에서는 레버리지·인버스와 위험 한도를 넘는 ETF도 빼거나 내리지 않고 점수대로 정렬한다")
	void keepsLeveragedInverseAndOverRiskLimitEtfsInScoreOrder() {
		RecommendationCandidate leveraged = candidate("000004", "KODEX AI 레버리지", 1, DistributionFrequency.MONTHLY,
			List.of("AI·기술"), 50L);
		RecommendationCandidate inverse = candidate("000005", "KODEX 인버스", 1, DistributionFrequency.MONTHLY,
			List.of(), 40L);
		SimilarityScores similarity = reflected(Map.of("000001", "0.60", "000002", "0.90", "000003", "0.80",
			"000004", "0.95", "000005", "0.99"));

		RecommendationRanking ranking = RecommendationRanking.rank(PROFILE, similarity,
			List.of(A, B, C, leveraged, inverse));

		// 레버리지 3/4·0.95 → 0.8500, 인버스 2/4·0.99 → 0.7450
		assertThat(ranking.scores()).extracting(RecommendationScore::ticker)
			.containsExactly("000004", "000002", "000001", "000005", "000003");
	}

	@Test
	@DisplayName("결과에 ETF별 성향 점수와 유사도 점수가 반올림하지 않은 채 함께 남는다")
	void keepsProfileAndSimilarityScoresPerEtf() {
		RecommendationRanking ranking = RecommendationRanking.rank(PROFILE, SIMILARITY, List.of(B));

		RecommendationScore score = ranking.scores().getFirst();
		assertThat(score.profileScore()).isEqualTo(new ProfileScore(3, 4));
		assertThat(score.similarityScore()).isEqualTo(new SimilarityScore(new BigDecimal("0.90")));
		assertThat(score.netAssets()).isEqualTo(200L);
	}

	@Test
	@DisplayName("관심 ETF를 반영했는데 임베딩이 없어 유사도 점수가 없는 후보 ETF는 추천 점수 순위에서 뺀다")
	void excludesCandidateWithoutEmbeddingWhenInterestEtfReflected() {
		SimilarityScores withoutC = reflected(Map.of("000001", "0.60", "000002", "0.90"));

		assertThat(RecommendationRanking.rank(PROFILE, withoutC, List.of(A, B, C)).scores())
			.extracting(RecommendationScore::ticker).containsExactly("000002", "000001");
		assertThat(RecommendationRanking.rank(NO_PROFILE, withoutC, List.of(A, B, C)).scores())
			.extracting(RecommendationScore::ticker).containsExactly("000002", "000001");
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
