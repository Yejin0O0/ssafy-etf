package com.ssafy.etf.recommendation;

import java.math.BigDecimal;

/**
 * 유사도 점수 (MVP-L04). 관심 ETF와 얼마나 비슷한지를 0~1로 나타낸다. 중간값이라 반올림하지 않는다. 화면별 최종 반올림(소수 넷째 자리 HALF_UP)은 추천 점수
 * 단계에서 한다.
 *
 * @param value 0~1. (코사인 유사도 + 1) ÷ 2
 */
public record SimilarityScore(BigDecimal value) {

	private static final BigDecimal TWO = BigDecimal.valueOf(2);

	public SimilarityScore {
		if (value == null || value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0) {
			throw new IllegalArgumentException("유사도 점수는 0~1이다: " + value);
		}
	}

	/** 부동소수 오차로 -1~1을 조금 넘은 코사인 유사도는 끝값으로 맞춘다 */
	public static SimilarityScore fromCosine(double cosine) {
		double clamped = Math.clamp(cosine, -1.0, 1.0);
		return new SimilarityScore(BigDecimal.valueOf(clamped).add(BigDecimal.ONE).divide(TWO));
	}

	/**
	 * 길이를 1로 맞춘 두 벡터의 코사인 유사도. 길이가 1이므로 내적과 같다.
	 *
	 * @throws IllegalArgumentException 차원이 다르면. 모델이 다른 벡터끼리는 비교하지 않는다(ADR 0024)
	 */
	static double cosine(float[] unitA, float[] unitB) {
		if (unitA.length != unitB.length) {
			throw new IllegalArgumentException("임베딩 차원이 다르다: " + unitA.length + ", " + unitB.length);
		}
		double dot = 0;
		for (int i = 0; i < unitA.length; i++) {
			dot += (double)unitA[i] * unitB[i];
		}
		return dot;
	}
}
