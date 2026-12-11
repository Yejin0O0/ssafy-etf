package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.ssafy.etf.datacollect.DistributionFrequency;

/**
 * 성향 점수 (MVP-L03, Issue #155).
 */
class ProfileScoreTest {

	@ParameterizedTest(name = "{0}, 위험 수준 {1} → {2}")
	@CsvSource({"S, 1, false", "S, 2, false", "S, 3, false", "S, 4, true", "S, 5, true", "S, 6, true", "D, 1, true",
		"D, 2, true", "D, 3, true", "D, 4, true", "D, 5, true", "D, 6, true"})
	@DisplayName("흔들림 축은 S가 위험 수준 4~6단계, D가 1~6단계와 일치한다")
	void swingMatchesRiskLevel(String swing, int riskLevel, boolean expected) {
		assertThat(ProfileScore.matchesSwing(swing, riskLevel)).isEqualTo(expected);
	}

	@ParameterizedTest(name = "시장대표 여부 {0} → {1}")
	@CsvSource({"true, true", "false, false"})
	@DisplayName("담는 방식 M은 시장대표 여부가 참인 ETF와 일치한다")
	void basketMMatchesMarketRepresentative(boolean isMarketRepresentative, boolean expected) {
		assertThat(ProfileScore.matchesBasket("M", isMarketRepresentative, List.of())).isEqualTo(expected);
	}

	@Test
	@DisplayName("담는 방식 T는 테마가 하나 이상 있는 ETF와 일치한다")
	void basketTMatchesThemes() {
		assertThat(ProfileScore.matchesBasket("T", true, List.of("반도체"))).isTrue();
		assertThat(ProfileScore.matchesBasket("T", true, List.of())).isFalse();
	}

	@ParameterizedTest(name = "{0}, {1} → {2}")
	@CsvSource({"I, MONTHLY, true", "I, QUARTERLY, true", "I, SEMI_ANNUAL, false", "I, ANNUAL, false",
		"I, NONE, false", "I, UNDETERMINED, false", "G, MONTHLY, false", "G, QUARTERLY, false", "G, SEMI_ANNUAL, true",
		"G, ANNUAL, true", "G, NONE, true", "G, UNDETERMINED, false"})
	@DisplayName("받는 방식 I는 분배 주기 월·분기, G는 반기·연·없음과 일치하고 판단 불가는 둘 다 불일치다")
	void payoutMatchesDistributionFrequency(String payout, DistributionFrequency frequency, boolean expected) {
		assertThat(ProfileScore.matchesPayout(payout, frequency, "KODEX 200")).isEqualTo(expected);
	}

	@ParameterizedTest(name = "분배 주기 {0}")
	@EnumSource(DistributionFrequency.class)
	@DisplayName("상품명에 TR이 있는 ETF는 분배 주기와 상관없이 받는 방식 G와 일치한다")
	void payoutGMatchesTotalReturnName(DistributionFrequency frequency) {
		assertThat(ProfileScore.matchesPayout("G", frequency, "KODEX 200TR")).isTrue();
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource({"KODEX 미국S&P500 INDUSTRIALS", "TIGER 미국STRATEGY", "ACE TRUST", "KODEX 200 ETR"})
	@DisplayName("영문 단어 안의 TR은 TR형이 아니다")
	void payoutGIgnoresTrInsideEnglishWord(String etfName) {
		assertThat(ProfileScore.matchesPayout("G", DistributionFrequency.MONTHLY, etfName)).isFalse();
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource({"KODEX 200TR", "TIGER 200 TR", "KODEX 미국S&P500TR(H)", "KOSEF 200TR액티브"})
	@DisplayName("앞뒤가 영문자가 아닌 TR은 TR형이다")
	void payoutGMatchesStandaloneTr(String etfName) {
		assertThat(ProfileScore.matchesPayout("G", DistributionFrequency.MONTHLY, etfName)).isTrue();
	}

	@Test
	@DisplayName("관심 분야는 테마 중 하나와 글자까지 같을 때만 일치한다")
	void interestTopicMatchesSameTheme() {
		assertThat(ProfileScore.matchesInterestTopic("반도체", List.of("AI·기술", "반도체"))).isTrue();
		assertThat(ProfileScore.matchesInterestTopic("AI·기술", List.of("AI"))).isFalse();
		assertThat(ProfileScore.matchesInterestTopic("2차전지", List.of())).isFalse();
	}

	@Test
	@DisplayName("관심 분야 일치는 담는 방식과 무관하게 반영된다")
	void interestTopicCountsForBasketM() {
		ProfileScoreEtf etf = new ProfileScoreEtf("TIGER 반도체", 2, false, List.of("반도체"),
			DistributionFrequency.UNDETERMINED);

		assertThat(ProfileScore.calculate(profile("S", "M", "I", "반도체", 3), etf).value()).isEqualByComparingTo("0.25");
	}

	@Test
	@DisplayName("투자 기간과 위험 한도는 성향 점수에 쓰지 않는다")
	void periodAndRiskLimitDoNotChangeScore() {
		ProfileScoreEtf etf = new ProfileScoreEtf("KODEX 200", 2, true, List.of(), DistributionFrequency.QUARTERLY);

		assertThat(ProfileScore.calculate(new RecommendationRiskProfile("D", "M", "I", "1년 안", "상관없음", 6), etf))
			.isEqualTo(ProfileScore.calculate(new RecommendationRiskProfile("D", "M", "I", "3년+", "상관없음", 1), etf));
	}

	@Test
	@DisplayName("관심 분야가 상관없음이면 조건 세 개 중 충족한 비율이다")
	void normalizesOverThreeConditions() {
		ProfileScoreEtf etf = new ProfileScoreEtf("KODEX 200", 5, true, List.of(), DistributionFrequency.ANNUAL);

		ProfileScore score = ProfileScore.calculate(profile("S", "M", "I", "상관없음", 3), etf);

		assertThat(score).isEqualTo(new ProfileScore(2, 3));
		assertThat(score.value()).isEqualTo(BigDecimal.TWO.divide(BigDecimal.valueOf(3), MathContext.DECIMAL64));
	}

	@Test
	@DisplayName("관심 분야가 있으면 조건 네 개 중 충족한 비율이다")
	void normalizesOverFourConditions() {
		ProfileScoreEtf etf = new ProfileScoreEtf("TIGER 반도체", 1, false, List.of("반도체"),
			DistributionFrequency.QUARTERLY);

		ProfileScore score = ProfileScore.calculate(profile("D", "T", "G", "반도체", 1), etf);

		assertThat(score).isEqualTo(new ProfileScore(3, 4));
		assertThat(score.value()).isEqualByComparingTo("0.75");
	}

	@Test
	@DisplayName("모두 충족하면 1, 하나도 충족하지 않으면 0이다")
	void scoreRangesFromZeroToOne() {
		ProfileScoreEtf etf = new ProfileScoreEtf("KODEX 200", 6, true, List.of(), DistributionFrequency.MONTHLY);

		assertThat(ProfileScore.calculate(profile("S", "M", "I", "상관없음", 3), etf).value())
			.isEqualByComparingTo(BigDecimal.ONE);
		assertThat(ProfileScore.calculate(profile("S", "T", "G", "반도체", 3),
			new ProfileScoreEtf("KODEX 레버리지", 1, false, List.of(), DistributionFrequency.MONTHLY)).value())
			.isEqualByComparingTo(BigDecimal.ZERO);
	}

	@Test
	@DisplayName("위험 수준이 비어 있으면 S와 D 모두 불충족이다")
	void missingRiskLevelFailsSwing() {
		assertThat(ProfileScore.matchesSwing("S", null)).isFalse();
		assertThat(ProfileScore.matchesSwing("D", null)).isFalse();
	}

	@Test
	@DisplayName("시장대표 여부가 미확인이면 M 불충족, 테마가 비어 있으면 T와 관심 분야 모두 불충족이다")
	void missingClassificationFailsBasketAndInterestTopic() {
		assertThat(ProfileScore.matchesBasket("M", null, List.of())).isFalse();
		assertThat(ProfileScore.matchesBasket("T", true, null)).isFalse();
		assertThat(ProfileScore.matchesInterestTopic("반도체", null)).isFalse();
	}

	@Test
	@DisplayName("분배 주기가 정보 미확인이면 I와 G 모두 불충족이고, TR형이면 G는 충족한다")
	void missingDistributionFrequencyFailsPayout() {
		assertThat(ProfileScore.matchesPayout("I", null, "KODEX 200")).isFalse();
		assertThat(ProfileScore.matchesPayout("G", null, "KODEX 200")).isFalse();
		assertThat(ProfileScore.matchesPayout("G", null, "KODEX 200TR")).isTrue();
		assertThat(ProfileScore.matchesPayout("G", null, null)).isFalse();
	}

	@Test
	@DisplayName("ETF 데이터가 모두 비어 있으면 성향 점수는 0이다")
	void allMissingScoresZero() {
		ProfileScoreEtf etf = new ProfileScoreEtf(null, null, null, null, null);

		assertThat(ProfileScore.calculate(profile("D", "T", "G", "반도체", 1), etf)).isEqualTo(new ProfileScore(0, 4));
	}

	@Test
	@DisplayName("테스트 결과가 없으면 성향 점수를 계산하지 않는다")
	void noRiskProfileHasNoScore() {
		ProfileScoreEtf etf = new ProfileScoreEtf("KODEX 200", 6, true, List.of(), DistributionFrequency.MONTHLY);

		assertThat(ProfileScore.calculate(Optional.empty(), etf)).isEmpty();
		assertThat(ProfileScore.calculate(Optional.of(profile("S", "M", "I", "상관없음", 3)), etf))
			.contains(new ProfileScore(3, 3));
	}

	@ParameterizedTest(name = "{0}/{1}")
	@CsvSource({"0, 0", "-1, 3", "4, 3"})
	@DisplayName("충족한 조건 수가 0~해당 조건 수를 벗어나면 성향 점수를 만들지 않는다")
	void rejectsOutOfRangeCounts(int matchedConditions, int conditions) {
		assertThatIllegalArgumentException().isThrownBy(() -> new ProfileScore(matchedConditions, conditions));
	}

	private static RecommendationRiskProfile profile(String swing, String basket, String payout,
		String interestTopic, int riskLimit) {
		return new RecommendationRiskProfile(swing, basket, payout, "1~3년", interestTopic, riskLimit);
	}
}
