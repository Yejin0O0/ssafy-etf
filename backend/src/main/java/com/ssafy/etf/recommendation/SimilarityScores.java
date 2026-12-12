package com.ssafy.etf.recommendation;

import java.util.Map;

/**
 * 후보 ETF별 유사도 점수 (MVP-L04).
 *
 * @param status 관심 ETF 반영 상태
 * @param scores 종목코드별 점수. {@link SimilarityStatus#REFLECTED}일 때만 값이 있고, 임베딩이 없는 후보 ETF는 키가 없다(0으로 대체하지 않는다)
 */
public record SimilarityScores(SimilarityStatus status, Map<String, SimilarityScore> scores) {

	public SimilarityScores {
		scores = Map.copyOf(scores);
		if (status != SimilarityStatus.REFLECTED && !scores.isEmpty()) {
			throw new IllegalArgumentException("반영하지 않은 상태에는 점수가 없다: " + status);
		}
	}

	static SimilarityScores noInterestEtf() {
		return new SimilarityScores(SimilarityStatus.NO_INTEREST_ETF, Map.of());
	}

	static SimilarityScores interestEtfPending() {
		return new SimilarityScores(SimilarityStatus.INTEREST_ETF_PENDING, Map.of());
	}
}
