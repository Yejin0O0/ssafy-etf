package com.ssafy.etf.recommendation;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.ssafy.etf.datacollect.DistributionFrequency;

/**
 * 성향 점수 (MVP-L03). 투자 성향 테스트 결과의 일치 조건 중 ETF가 충족한 비율이다. 중간값이라 반올림하지 않고 분자·분모를 그대로 둔다.
 *
 * @param matchedConditions 충족한 조건 수
 * @param conditions 해당하는 조건 수
 */
public record ProfileScore(int matchedConditions, int conditions) {

	/** 관심 분야에서 조건이 되지 않는 값 */
	static final String ANY_INTEREST_TOPIC = "상관없음";

	private static final int S_MIN_RISK_LEVEL = 4;
	/** 앞뒤가 영문자가 아닌 TR. INDUSTRIALS·STRATEGY 안의 TR은 걸리지 않는다 */
	private static final Pattern TOTAL_RETURN_MARK = Pattern.compile("(?<![A-Za-z])TR(?![A-Za-z])");
	private static final Set<DistributionFrequency> INCOME = Set.of(DistributionFrequency.MONTHLY,
		DistributionFrequency.QUARTERLY);
	private static final Set<DistributionFrequency> GROWTH = Set.of(DistributionFrequency.SEMI_ANNUAL,
		DistributionFrequency.ANNUAL, DistributionFrequency.NONE);

	public ProfileScore {
		if (conditions <= 0 || matchedConditions < 0 || matchedConditions > conditions) {
			throw new IllegalArgumentException("성향 점수 조건 수가 맞지 않는다: " + matchedConditions + "/" + conditions);
		}
	}

	/**
	 * 0~1 점수. 2/3처럼 나누어떨어지지 않는 값은 {@link MathContext#DECIMAL64}(유효숫자 16자리, HALF_EVEN)로 나타낸다. 화면별 최종 반올림(소수
	 * 넷째 자리 HALF_UP)은 추천 점수 단계에서 한다.
	 */
	public BigDecimal value() {
		return BigDecimal.valueOf(matchedConditions).divide(BigDecimal.valueOf(conditions), MathContext.DECIMAL64);
	}

	/**
	 * 테스트 결과가 없으면(빈 값) 성향 점수를 계산하지 않고 빈 값을 돌려준다.
	 *
	 * @param profile {@link RecommendationRiskProfileService}의 {@code forMember}·{@code forGuest} 결과
	 */
	public static Optional<ProfileScore> calculate(Optional<RecommendationRiskProfile> profile, ProfileScoreEtf etf) {
		return profile.map(present -> calculate(present, etf));
	}

	/**
	 * 조건은 흔들림·담는 방식·받는 방식 세 개이고, 관심 분야가 '상관없음'이 아니면 하나 더한다. 투자 기간과 위험 한도는 쓰지 않는다(위험 한도는 카드 안전 필터, 기간은 위험 한도에 반영돼 있다).
	 */
	public static ProfileScore calculate(RecommendationRiskProfile profile, ProfileScoreEtf etf) {
		List<Boolean> results = new ArrayList<>();
		results.add(matchesSwing(profile.swing(), etf.riskLevel()));
		results.add(matchesBasket(profile.basket(), etf.isMarketRepresentative(), etf.themes()));
		results.add(matchesPayout(profile.payout(), etf.distributionFrequency(), etf.etfName()));
		if (!ANY_INTEREST_TOPIC.equals(profile.interestTopic())) {
			results.add(matchesInterestTopic(profile.interestTopic(), etf.themes()));
		}
		int matched = (int)results.stream().filter(Boolean::booleanValue).count();
		return new ProfileScore(matched, results.size());
	}

	/** S는 위험 수준 4~6단계, D는 1~6단계(전체)와 일치한다. 위험 수준이 비어 있으면 둘 다 불충족이다 */
	static boolean matchesSwing(String swing, Integer riskLevel) {
		if (riskLevel == null) {
			return false;
		}
		return "D".equals(swing) || riskLevel >= S_MIN_RISK_LEVEL;
	}

	/** M은 시장대표 여부가 참, T는 테마가 하나 이상 있으면 일치한다. 미확인은 불충족이다 */
	static boolean matchesBasket(String basket, Boolean isMarketRepresentative, List<String> themes) {
		if ("M".equals(basket)) {
			return Boolean.TRUE.equals(isMarketRepresentative);
		}
		return themes != null && !themes.isEmpty();
	}

	/**
	 * I는 분배 주기 월·분기, G는 TR형(상품명에 앞뒤가 영문자가 아닌 'TR') 또는 반기·연·없음과 일치한다. TR형은 분배금을 재투자하므로 분배 주기와
	 * 상관없이 G와 일치한다. TR형이 아니면 판단 불가와 정보 미확인({@code null})은 I·G 모두 불충족이다.
	 */
	static boolean matchesPayout(String payout, DistributionFrequency frequency, String etfName) {
		if ("I".equals(payout)) {
			return frequency != null && INCOME.contains(frequency);
		}
		boolean totalReturn = etfName != null && TOTAL_RETURN_MARK.matcher(etfName).find();
		return totalReturn || frequency != null && GROWTH.contains(frequency);
	}

	/** 테마 중 하나가 관심 분야와 글자까지 같으면 일치한다. 테마가 비어 있으면 불충족이다 */
	static boolean matchesInterestTopic(String interestTopic, List<String> themes) {
		return themes != null && themes.contains(interestTopic);
	}
}
