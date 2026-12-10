package com.ssafy.etf.riskprofile;

import java.util.List;

/**
 * 채점 결과 (MVP-T04).
 *
 * @param profileType 투자 성향 유형 코드 (예: S-M-I)
 * @param investmentPeriod 투자 기간 (1년 안 / 1~3년 / 3년+)
 * @param interestTopic 관심 분야 (반도체 / AI·기술 / 2차전지 / 상관없음)
 * @param riskLimit 위험 한도 (design/risk-level.md 2절). 비교는 isWithinRiskLimit로만 한다
 * @param axes 흔들림-담는 방식-받는 방식 순의 축별 판정
 */
public record RiskProfileScore(String profileType, String investmentPeriod, String interestTopic, int riskLimit,
	List<Axis> axes) {

	public RiskProfileScore {
		axes = List.copyOf(axes);
	}

	/**
	 * 성향 축 하나의 판정.
	 *
	 * @param axis SWING 가격이 출렁일 때, BASKET 담는 방식, PAYOUT 받는 방식
	 * @param side 판정값 (S/D, M/T, I/G)
	 * @param reason 축별 근거 문장. 콘텐츠에 아직 없으면 null
	 */
	public record Axis(String axis, String side, String reason) {
	}
}
