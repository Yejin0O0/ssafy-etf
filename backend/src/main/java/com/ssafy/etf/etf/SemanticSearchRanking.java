package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.Predicate;

import com.ssafy.etf.recommendation.CardSafetyFilter;

/**
 * 자연어 검색의 좁히기와 관련도순 (MVP-L10 보충 좁히기와 정렬). 상장 ETF 약 1,200개를 메모리에서 거르고 줄 세운다(ADR 0036).
 */
final class SemanticSearchRanking {

	private SemanticSearchRanking() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param conditions 조건 빼기를 적용한 해석 조건
	 * @param similarity 남은 의미가 있을 때 종목코드별 유사도. 임베딩이 없으면 빈 값이다. 남은 의미가 없으면 {@code null}
	 * @param threshold 필터 조건 없이 유사도만으로 좁힐 때 남길 최소 유사도
	 * @return 관련도순으로 줄 세운 종목코드
	 */
	static List<String> rank(List<SemanticSearchTarget> targets, List<SearchCondition> conditions,
		Function<String, OptionalDouble> similarity, double threshold) {
		List<SearchCondition> filters = conditions.stream().filter(condition -> !condition.key().isSort()).toList();
		Predicate<SemanticSearchTarget> passes = target -> filters.stream().allMatch(filter -> passes(target, filter));
		Comparator<Scored> order = Comparator.comparingInt(scored -> 0);
		for (SearchCondition condition : conditions) {
			if (condition.key() == SearchConditionKey.TOTAL_FEE) {
				order = order.thenComparing(scored -> scored.target().totalFee(),
					Comparator.nullsLast(Comparator.naturalOrder()));
			} else if (condition.key() == SearchConditionKey.DISTRIBUTION_RATE) {
				order = order.thenComparing(scored -> scored.target().distributionRate(),
					Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()));
			}
		}
		order = order.thenComparing(Scored::similarity, Comparator.nullsLast(Comparator.<Double>reverseOrder()))
			.thenComparing(scored -> scored.target().netAssets(), Comparator.nullsLast(Comparator.<Long>reverseOrder()))
			.thenComparing(scored -> scored.target().ticker());
		boolean similarityOnly = filters.isEmpty() && similarity != null;
		return targets.stream()
			.filter(passes)
			.map(target -> new Scored(target, score(similarity, target.ticker())))
			.filter(scored -> !similarityOnly || (scored.similarity() != null && scored.similarity() >= threshold))
			.sorted(order)
			.map(scored -> scored.target().ticker())
			.toList();
	}

	private static Double score(Function<String, OptionalDouble> similarity, String ticker) {
		if (similarity == null) {
			return null;
		}
		OptionalDouble value = similarity.apply(ticker);
		return value.isPresent() ? value.getAsDouble() : null;
	}

	private static boolean passes(SemanticSearchTarget target, SearchCondition filter) {
		String value = filter.value();
		return switch (filter.key()) {
			case ASSET_CLASS -> value.equals(target.assetClass());
			case REGION -> value.equals(target.region());
			case THEME -> target.themes() != null && target.themes().contains(value);
			case RISK_LEVEL -> target.riskLevel() != null
				&& CardSafetyFilter.isWithinRiskLimit(target.riskLevel(), Integer.parseInt(value));
			case YIELD_MULTIPLE -> target.yieldMultiple() != null && ("LEVERAGE".equals(value)
				? target.yieldMultiple().compareTo(BigDecimal.ONE) > 0
				: target.yieldMultiple().signum() < 0);
			case CURRENCY_HEDGED -> target.currencyHedged() != null
				&& target.currencyHedged() == Boolean.parseBoolean(value);
			case ISSUER -> value.equals(target.issuer());
			case TOTAL_FEE, DISTRIBUTION_RATE -> true;
		};
	}

	private record Scored(SemanticSearchTarget target, Double similarity) {
	}
}
