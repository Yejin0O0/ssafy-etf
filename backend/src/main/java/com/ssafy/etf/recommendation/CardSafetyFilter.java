package com.ssafy.etf.recommendation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.OptionalInt;

import com.ssafy.etf.datacollect.TradingCalendar;

/**
 * AI 추천 카드 후보를 거르는 규칙 (MVP-L06, ADR 0028). 카드 안전 필터와 카드 필수값(위험 수준·총보수) 규칙을 함께 본다. 점수는 바꾸지 않는다.
 *
 * @param riskLimit 위험 한도. 테스트 결과가 없으면 비어 있고 위험 한도 필터를 적용하지 않는다
 * @param expectedBaseDate 기대 기준일
 * @param calendar 거래일 수를 세는 달력. 수집 배치와 같은 달력이다
 */
public record CardSafetyFilter(OptionalInt riskLimit, LocalDate expectedBaseDate, TradingCalendar calendar) {

	/** 카드 데이터 기준일이 기대 기준일보다 이만큼 이상 오래되면 뺀다 */
	static final int STALE_TRADING_DAYS = 5;

	/** 위험 수준이 위험 한도 안인지. 1단계가 가장 위험하다. 위험 수준과 위험 한도는 이 함수로만 비교한다 (risk-level.md) */
	public static boolean isWithinRiskLimit(int riskLevel, int riskLimit) {
		return riskLevel >= riskLimit;
	}

	boolean passes(AiRecommendationCardCandidate candidate) {
		Integer riskLevel = candidate.riskLevel();
		if (riskLevel == null || candidate.totalFee() == null) {
			return false;
		}
		if (riskLimit.isPresent() && !isWithinRiskLimit(riskLevel, riskLimit.getAsInt())) {
			return false;
		}
		// 단기 자금용이거나 미확인이면 뺀다
		if (!Boolean.FALSE.equals(candidate.isShortTermCash())) {
			return false;
		}
		// 레버리지·인버스(추종 배수 1이 아님)이거나 추종 배수가 미확인이면 뺀다
		BigDecimal yieldMultiple = candidate.yieldMultiple();
		if (yieldMultiple == null || yieldMultiple.compareTo(BigDecimal.ONE) != 0) {
			return false;
		}
		LocalDate cardDataBaseDate = candidate.cardDataBaseDate();
		return cardDataBaseDate != null
			&& !calendar.isAtLeastTradingDaysOlder(cardDataBaseDate, expectedBaseDate, STALE_TRADING_DAYS);
	}
}
