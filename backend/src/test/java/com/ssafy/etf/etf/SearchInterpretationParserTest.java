package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LLM 응답을 해석 조건으로 바꾼다. 허용값 밖 값은 버린다 (MVP-L10 보충 해석 조건, Issue #310).
 */
class SearchInterpretationParserTest {

	private static final Set<String> ISSUERS = Set.of("삼성자산운용", "미래에셋자산운용");

	@Test
	@DisplayName("허용값 안의 조건은 표 순서(필터 → 정렬)로 해석 조건이 된다")
	void parsesAllowedConditionsInTableOrder() {
		Map<String, Object> raw = new HashMap<>();
		raw.put("searchIntent", "ETF_SEARCH");
		raw.put("highDistributionRate", true);
		raw.put("lowTotalFee", true);
		raw.put("theme", "반도체");
		raw.put("region", "US");
		raw.put("assetClass", "STOCK");
		raw.put("riskLevel", 5);
		raw.put("yieldMultiple", "LEVERAGE");
		raw.put("currencyHedged", false);
		raw.put("issuer", "삼성자산운용");
		raw.put("remainingText", " 엔비디아 많이 담은 ");

		SearchInterpretation result = SearchInterpretationParser.parse(raw, ISSUERS);

		assertThat(result.searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(result.conditions()).containsExactly(
			new SearchCondition(SearchConditionKey.ASSET_CLASS, "STOCK"),
			new SearchCondition(SearchConditionKey.REGION, "US"),
			new SearchCondition(SearchConditionKey.THEME, "반도체"),
			new SearchCondition(SearchConditionKey.RISK_LEVEL, "5"),
			new SearchCondition(SearchConditionKey.YIELD_MULTIPLE, "LEVERAGE"),
			new SearchCondition(SearchConditionKey.CURRENCY_HEDGED, "false"),
			new SearchCondition(SearchConditionKey.ISSUER, "삼성자산운용"),
			new SearchCondition(SearchConditionKey.TOTAL_FEE, null),
			new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null));
		assertThat(result.remainingText()).isEqualTo("엔비디아 많이 담은");
	}

	@Test
	@DisplayName("허용값 밖 값은 버리고 나머지 조건만 남긴다")
	void dropsValuesOutsideAllowedSet() {
		Map<String, Object> raw = new HashMap<>();
		raw.put("searchIntent", "ETF_SEARCH");
		raw.put("region", "JAPAN");
		raw.put("assetClass", "주식");
		raw.put("theme", "바이오");
		raw.put("riskLevel", 9);
		raw.put("yieldMultiple", "3X");
		raw.put("currencyHedged", "yes");
		raw.put("issuer", "없는운용");
		raw.put("lowTotalFee", "true");
		raw.put("highDistributionRate", true);
		raw.put("remainingText", 42);

		SearchInterpretation result = SearchInterpretationParser.parse(raw, ISSUERS);

		assertThat(result.conditions())
			.containsExactly(new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null));
		assertThat(result.remainingText()).isEmpty();
	}

	@Test
	@DisplayName("searchIntent가 OTHER면 조건과 남은 검색어를 쓰지 않는다")
	void otherIntentHasNoConditions() {
		Map<String, Object> raw = new HashMap<>();
		raw.put("searchIntent", "OTHER");
		raw.put("theme", "반도체");
		raw.put("remainingText", "오늘 사도 돼");

		SearchInterpretation result = SearchInterpretationParser.parse(raw, ISSUERS);

		assertThat(result.searchIntent()).isEqualTo(SearchIntent.OTHER);
		assertThat(result.conditions()).isEmpty();
		assertThat(result.remainingText()).isEmpty();
	}

	@Test
	@DisplayName("searchIntent가 없거나 허용값 밖이면 ETF를 찾는 검색으로 본다")
	void missingIntentIsEtfSearch() {
		assertThat(SearchInterpretationParser.parse(Map.of("searchIntent", "MAYBE"), ISSUERS).searchIntent())
			.isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(SearchInterpretationParser.parse(Map.of(), ISSUERS).searchIntent())
			.isEqualTo(SearchIntent.ETF_SEARCH);
	}
}
