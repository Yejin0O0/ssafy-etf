package com.ssafy.etf.recommendation;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * ETF 하나의 추천 점수 (MVP-L05). 합산에 쓴 성향 점수와 유사도 점수를 반올림하지 않은 채 함께 남긴다.
 * <p>
 * 패키지 밖에서 임의의 점수로 만들지 못하게 공개하지 않는다. 점수는 {@link #of}로만 만든다.
 *
 * @param ticker 종목코드
 * @param netAssets 순자산총액(원). {@code null}은 결측
 * @param profileScore 성향 점수. 테스트 결과가 없으면 {@code null}
 * @param similarityScore 유사도 점수. 관심 ETF를 반영하지 않았으면 {@code null}
 * @param value 추천 점수. 소수 넷째 자리까지 HALF_UP으로 반올림한 값이고 정렬은 이 값으로 비교한다
 */
record RecommendationScore(String ticker, Long netAssets, ProfileScore profileScore,
	SimilarityScore similarityScore, BigDecimal value) {

	static final int SCALE = 4;
	private static final BigDecimal TWO = BigDecimal.valueOf(2);

	/**
	 * 두 점수가 모두 있으면 0.5 × 성향 점수 + 0.5 × 유사도 점수, 한쪽만 있으면 그 점수다. 중간값은 반올림하지 않고 마지막에만 반올림한다.
	 * <p>
	 * 성향 점수는 2/3처럼 나누어떨어지지 않을 수 있어 {@link ProfileScore#value()}(유효숫자 16자리) 대신 분수로 계산한다. 두 점수가 있으면
	 * (충족 조건 수 + 유사도 점수 × 조건 수) ÷ (2 × 조건 수)를 한 번만 나눈다.
	 *
	 * @throws IllegalArgumentException 두 점수가 모두 없으면
	 */
	static RecommendationScore of(RecommendationCandidate candidate, ProfileScore profileScore,
		SimilarityScore similarityScore) {
		BigDecimal numerator;
		BigDecimal denominator;
		if (profileScore != null) {
			BigDecimal conditions = BigDecimal.valueOf(profileScore.conditions());
			numerator = BigDecimal.valueOf(profileScore.matchedConditions());
			denominator = conditions;
			if (similarityScore != null) {
				numerator = numerator.add(similarityScore.value().multiply(conditions));
				denominator = conditions.multiply(TWO);
			}
		} else if (similarityScore != null) {
			numerator = similarityScore.value();
			denominator = BigDecimal.ONE;
		} else {
			throw new IllegalArgumentException("추천 요소 점수가 없다: " + candidate.ticker());
		}
		return new RecommendationScore(candidate.ticker(), candidate.netAssets(), profileScore, similarityScore,
			numerator.divide(denominator, SCALE, RoundingMode.HALF_UP));
	}
}
