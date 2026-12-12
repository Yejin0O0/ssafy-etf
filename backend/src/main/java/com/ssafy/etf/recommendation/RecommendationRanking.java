package com.ssafy.etf.recommendation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 추천 점수 순으로 정렬한 후보 ETF (MVP-L05). 결과를 쓰는 곳은 AI 추천 카드(MVP-L06)다.
 *
 * @param hasRecommendationFactor 추천 요소(테스트 결과, 임베딩이 있는 관심 ETF)가 하나라도 있는지. 거짓이면 ETF 대신 테스트 안내를 보여 준다
 * @param similarityStatus 관심 ETF 반영 상태. {@link SimilarityStatus#INTEREST_ETF_PENDING}이면 반영 대기 안내를 함께 보여 준다
 * @param scores 추천 점수가 높은 순. 추천 요소가 없으면 비어 있다
 */
public record RecommendationRanking(boolean hasRecommendationFactor, SimilarityStatus similarityStatus,
	List<RecommendationScore> scores) {

	/** 추천 점수 높은 순 → 순자산총액 큰 순(결측은 뒤) → 종목코드 문자열 오름차순 */
	static final Comparator<RecommendationScore> ORDER = Comparator.comparing(RecommendationScore::value)
		.reversed()
		.thenComparing(RecommendationScore::netAssets, Comparator.nullsLast(Comparator.reverseOrder()))
		.thenComparing(RecommendationScore::ticker);

	public RecommendationRanking {
		scores = List.copyOf(scores);
	}

	/**
	 * 테스트 결과가 있으면 성향 점수를, 관심 ETF가 반영됐으면({@link SimilarityStatus#REFLECTED}) 유사도 점수를 쓴다. 관심 ETF가 없거나 반영
	 * 대기면 유사도 점수 없이 계산한다.
	 * <p>
	 * 점수 단계에서는 레버리지·인버스, 위험 한도 초과 ETF도 빼거나 내리지 않는다(카드 안전 필터는 MVP-L06). 다만 관심 ETF가 반영됐는데 임베딩이
	 * 없어 유사도 점수가 없는 후보는 관심 기반 추천 후보에서 제외한다(MVP-L04).
	 *
	 * @param profile {@link RecommendationRiskProfileService} 결과. 빈 값은 테스트 결과 없음
	 * @param similarity {@link SimilarityScoreService} 결과
	 * @param candidates 점수를 매길 후보 ETF
	 */
	public static RecommendationRanking rank(Optional<RecommendationRiskProfile> profile, SimilarityScores similarity,
		Collection<RecommendationCandidate> candidates) {
		boolean similarityReflected = similarity.status() == SimilarityStatus.REFLECTED;
		if (profile.isEmpty() && !similarityReflected) {
			return new RecommendationRanking(false, similarity.status(), List.of());
		}
		List<RecommendationScore> scores = new ArrayList<>();
		for (RecommendationCandidate candidate : candidates) {
			SimilarityScore similarityScore = similarity.scores().get(candidate.ticker());
			if (similarityReflected && similarityScore == null) {
				continue;
			}
			ProfileScore profileScore = profile.map(present -> ProfileScore.calculate(present, candidate.etf()))
				.orElse(null);
			scores.add(RecommendationScore.of(candidate, profileScore, similarityScore));
		}
		scores.sort(ORDER);
		return new RecommendationRanking(true, similarity.status(), scores);
	}
}
