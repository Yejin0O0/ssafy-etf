package com.ssafy.etf.etf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LLM이 돌려준 JSON 값을 해석 조건으로 바꾼다 (MVP-L10 보충 해석 조건). 스키마의 허용값 밖 값은 그 조건만 버리고 나머지로 검색한다.
 */
final class SearchInterpretationParser {

	static final Set<String> ASSET_CLASSES = Set.of("STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED",
		"OTHER");
	static final Set<String> REGIONS = Set.of("DOMESTIC", "US", "OTHER_OVERSEAS");
	/** 분류 규칙 테마 키워드 사전의 테마 이름 */
	static final Set<String> THEMES = Set.of("반도체", "AI·기술", "2차전지");
	static final Set<String> YIELD_MULTIPLES = Set.of("LEVERAGE", "INVERSE");
	static final int MIN_RISK_LEVEL = 1;
	static final int MAX_RISK_LEVEL = 6;

	private SearchInterpretationParser() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param raw LLM 응답 JSON을 읽은 값
	 * @param issuers 상장 ETF의 운용사 이름. 운용사 조건은 이 중 하나여야 한다
	 */
	static SearchInterpretation parse(Map<String, ?> raw, Set<String> issuers) {
		if ("OTHER".equals(raw.get("searchIntent"))) {
			return new SearchInterpretation(SearchIntent.OTHER, List.of(), "");
		}
		List<SearchCondition> conditions = new ArrayList<>();
		addIfAllowed(conditions, SearchConditionKey.ASSET_CLASS, raw.get("assetClass"), ASSET_CLASSES);
		addIfAllowed(conditions, SearchConditionKey.REGION, raw.get("region"), REGIONS);
		addIfAllowed(conditions, SearchConditionKey.THEME, raw.get("theme"), THEMES);
		if (raw.get("riskLevel") instanceof Integer level && level >= MIN_RISK_LEVEL && level <= MAX_RISK_LEVEL) {
			conditions.add(new SearchCondition(SearchConditionKey.RISK_LEVEL, level.toString()));
		}
		addIfAllowed(conditions, SearchConditionKey.YIELD_MULTIPLE, raw.get("yieldMultiple"), YIELD_MULTIPLES);
		if (raw.get("currencyHedged") instanceof Boolean hedged) {
			conditions.add(new SearchCondition(SearchConditionKey.CURRENCY_HEDGED, hedged.toString()));
		}
		addIfAllowed(conditions, SearchConditionKey.ISSUER, raw.get("issuer"), issuers);
		if (Boolean.TRUE.equals(raw.get("lowTotalFee"))) {
			conditions.add(new SearchCondition(SearchConditionKey.TOTAL_FEE, null));
		}
		if (Boolean.TRUE.equals(raw.get("highDistributionRate"))) {
			conditions.add(new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null));
		}
		String remaining = raw.get("remainingText") instanceof String text ? text.strip() : "";
		return new SearchInterpretation(SearchIntent.ETF_SEARCH, conditions, remaining);
	}

	private static void addIfAllowed(List<SearchCondition> conditions, SearchConditionKey key, Object value,
		Set<String> allowed) {
		if (value instanceof String text && allowed.contains(text)) {
			conditions.add(new SearchCondition(key, text));
		}
	}
}
