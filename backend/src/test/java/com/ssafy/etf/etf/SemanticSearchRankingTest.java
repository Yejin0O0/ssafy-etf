package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 자연어 검색의 좁히기와 관련도순 (MVP-L10 보충 좁히기와 정렬, Issue #310).
 */
class SemanticSearchRankingTest {

	private static final double THRESHOLD = 0.3;

	@Test
	@DisplayName("필터 조건은 모두 만족해야 하고(AND), 값이 비어 있는 ETF는 그 조건을 통과하지 않는다")
	void filtersAreAndAndNullFails() {
		List<SemanticSearchTarget> targets = List.of(
			target("A00001").region("US").themes("반도체").build(),
			target("A00002").region("DOMESTIC").themes("반도체").build(),
			target("A00003").region(null).themes("반도체").build(),
			target("A00004").region("US").themes().build(),
			target("A00005").region("US").themes((String[])null).build());

		List<String> tickers = SemanticSearchRanking.rank(targets,
			List.of(condition(SearchConditionKey.REGION, "US"), condition(SearchConditionKey.THEME, "반도체")), null,
			THRESHOLD);

		assertThat(tickers).containsExactly("A00001");
	}

	@Test
	@DisplayName("자산 유형·위험 수준 조건·추종 배수·환헤지·운용사 필터를 각각 건다")
	void eachFilterKind() {
		List<SemanticSearchTarget> targets = List.of(
			target("B00001").assetClass("BOND").riskLevel(5).yieldMultiple("1").hedged(true).issuer("삼성자산운용").build(),
			target("B00002").assetClass("BOND").riskLevel(4).yieldMultiple("1").hedged(true).issuer("삼성자산운용").build(),
			target("B00003").assetClass("BOND").riskLevel(null).yieldMultiple("1").hedged(true)
				.issuer("삼성자산운용").build(),
			target("B00004").assetClass("STOCK").riskLevel(6).yieldMultiple("2").hedged(false)
				.issuer("미래에셋자산운용").build(),
			target("B00005").assetClass("STOCK").riskLevel(6).yieldMultiple("-1").hedged(null).issuer(null).build());

		assertThat(rank(targets, condition(SearchConditionKey.ASSET_CLASS, "BOND")))
			.containsExactly("B00001", "B00002", "B00003");
		// 위험 수준 조건 5는 위험 수준 5·6만 통과한다(isWithinRiskLimit). 값이 없으면 통과하지 않는다
		assertThat(rank(targets, condition(SearchConditionKey.RISK_LEVEL, "5")))
			.containsExactly("B00001", "B00004", "B00005");
		assertThat(rank(targets, condition(SearchConditionKey.YIELD_MULTIPLE, "LEVERAGE"))).containsExactly("B00004");
		assertThat(rank(targets, condition(SearchConditionKey.YIELD_MULTIPLE, "INVERSE"))).containsExactly("B00005");
		assertThat(rank(targets, condition(SearchConditionKey.CURRENCY_HEDGED, "false"))).containsExactly("B00004");
		assertThat(rank(targets, condition(SearchConditionKey.ISSUER, "미래에셋자산운용"))).containsExactly("B00004");
	}

	@Test
	@DisplayName("관련도순은 정렬 조건 → 유사도 높은 순 → 순자산총액 큰 순 → 종목코드 순이다")
	void relevanceOrder() {
		List<SemanticSearchTarget> targets = List.of(
			target("C00001").themes("반도체").distributionRate("3.0").netAssets(100L).build(),
			target("C00002").themes("반도체").distributionRate("5.0").netAssets(100L).build(),
			target("C00003").themes("반도체").distributionRate("3.0").netAssets(900L).build(),
			target("C00004").themes("반도체").distributionRate("3.0").netAssets(900L).build(),
			target("C00005").themes("반도체").distributionRate(null).netAssets(999L).build(),
			target("C00006").themes("반도체").distributionRate("3.0").netAssets(null).build());
		Map<String, Double> scores = Map.of("C00001", 0.9, "C00003", 0.5, "C00004", 0.5, "C00006", 0.5);
		Function<String, OptionalDouble> similarity = ticker -> scores.containsKey(ticker)
			? OptionalDouble.of(scores.get(ticker)) : OptionalDouble.empty();

		List<String> tickers = SemanticSearchRanking.rank(targets,
			List.of(condition(SearchConditionKey.THEME, "반도체"), condition(SearchConditionKey.DISTRIBUTION_RATE, null)),
			similarity, THRESHOLD);

		// 분배율 → 유사도(임베딩이 없으면 맨 아래) → 순자산총액(비면 맨 아래) → 종목코드. 분배율이 비면 맨 아래다
		assertThat(tickers).containsExactly("C00002", "C00001", "C00003", "C00004", "C00006", "C00005");
	}

	@Test
	@DisplayName("정렬 조건이 여럿이면 표 순서(총보수 → 분배율)로 줄 세운다. 총보수는 낮은 순이다")
	void multipleSortConditionsInTableOrder() {
		List<SemanticSearchTarget> targets = List.of(
			target("D00001").totalFee("0.5").distributionRate("1.0").build(),
			target("D00002").totalFee("0.1").distributionRate("1.0").build(),
			target("D00003").totalFee("0.1").distributionRate("4.0").build(),
			// 분배율이 가장 높지만 총보수가 우선이라 D00002 뒤다
			target("D00004").totalFee("0.5").distributionRate("9.0").build());

		List<String> tickers = SemanticSearchRanking.rank(targets,
			List.of(condition(SearchConditionKey.TOTAL_FEE, null),
				condition(SearchConditionKey.DISTRIBUTION_RATE, null)),
			null, THRESHOLD);

		assertThat(tickers).containsExactly("D00003", "D00002", "D00004", "D00001");
	}

	@Test
	@DisplayName("필터 조건이 없고 남은 의미만 있으면 유사도 기준값 이상인 ETF만 남기고, 임베딩이 없는 ETF는 뺀다")
	void similarityOnlyKeepsAboveThreshold() {
		List<SemanticSearchTarget> targets = List.of(target("E00001").build(), target("E00002").build(),
			target("E00003").build(), target("E00004").build());
		Map<String, Double> scores = Map.of("E00001", 0.31, "E00002", 0.29, "E00003", 0.3);
		Function<String, OptionalDouble> similarity = ticker -> scores.containsKey(ticker)
			? OptionalDouble.of(scores.get(ticker)) : OptionalDouble.empty();

		assertThat(SemanticSearchRanking.rank(targets, List.of(), similarity, THRESHOLD))
			.containsExactly("E00001", "E00003");
	}

	private static List<String> rank(List<SemanticSearchTarget> targets, SearchCondition condition) {
		return SemanticSearchRanking.rank(targets, List.of(condition), null, THRESHOLD);
	}

	private static SearchCondition condition(SearchConditionKey key, String value) {
		return new SearchCondition(key, value);
	}

	private static Builder target(String ticker) {
		return new Builder(ticker);
	}

	private static final class Builder {
		private final String ticker;
		private String assetClass;
		private String region;
		private List<String> themes = List.of();
		private Integer riskLevel;
		private BigDecimal yieldMultiple;
		private Boolean hedged;
		private String issuer;
		private BigDecimal totalFee;
		private BigDecimal distributionRate;
		private Long netAssets;

		Builder(String ticker) {
			this.ticker = ticker;
		}

		Builder assetClass(String value) {
			assetClass = value;
			return this;
		}

		Builder region(String value) {
			region = value;
			return this;
		}

		Builder themes(String... values) {
			themes = values == null ? null : List.of(values);
			return this;
		}

		Builder riskLevel(Integer value) {
			riskLevel = value;
			return this;
		}

		Builder yieldMultiple(String value) {
			yieldMultiple = new BigDecimal(value);
			return this;
		}

		Builder hedged(Boolean value) {
			hedged = value;
			return this;
		}

		Builder issuer(String value) {
			issuer = value;
			return this;
		}

		Builder totalFee(String value) {
			totalFee = new BigDecimal(value);
			return this;
		}

		Builder distributionRate(String value) {
			distributionRate = value == null ? null : new BigDecimal(value);
			return this;
		}

		Builder netAssets(Long value) {
			netAssets = value;
			return this;
		}

		SemanticSearchTarget build() {
			return new SemanticSearchTarget(ticker, assetClass, region, themes, riskLevel, yieldMultiple, hedged,
				issuer, totalFee, distributionRate, netAssets);
		}
	}
}
