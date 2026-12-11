package com.ssafy.etf.recommendation;

/**
 * 추천이 쓰는 투자 성향 테스트 결과 (MVP-L03). 다섯 값과 위험 한도이고, 회원·비회원 모두 이 형식으로 받는다.
 *
 * @param swing 가격이 출렁일 때 (S / D)
 * @param basket 담는 방식 (M / T)
 * @param payout 받는 방식 (I / G)
 * @param investmentPeriod 투자 기간 (1년 안 / 1~3년 / 3년+). 점수에 쓰지 않고 위험 한도에만 반영돼 있다
 * @param interestTopic 관심 분야 (반도체 / AI·기술 / 2차전지 / 상관없음). ETF 테마와 글자까지 같은지로 매칭한다
 * @param riskLimit 위험 한도 (design/risk-level.md 2절). 비교는 isWithinRiskLimit로만 한다
 */
public record RecommendationRiskProfile(String swing, String basket, String payout, String investmentPeriod,
	String interestTopic, int riskLimit) {
}
