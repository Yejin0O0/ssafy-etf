package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.ssafy.etf.datacollect.EtfroProductDetail.Distribution;
import com.ssafy.etf.datacollect.EtfroProductDetail.Fee;
import com.ssafy.etf.datacollect.EtfroProductDetail.Holding;
import com.ssafy.etf.datacollect.EtfroProductDetail.ListShape;
import com.ssafy.etf.datacollect.EtfroProductDetail.TopHolding;

import tools.jackson.databind.JsonNode;

/**
 * ETFro 종목 응답({@code /etf/{코드}.json})에서 보수·구성종목·분배금을 읽는다. 결측은 {@link EtfroProductParser}와 같은 규칙으로 읽는다
 * (field-mapping.md 공통 결측 규칙). 트리는 {@link EtfroProductParser#readTree}로 만든다.
 */
public final class EtfroProductDetailParser {

	/** 칼럼 길이·자릿수(V5 {@code etf_holding}, {@code etf_fee}, {@code etf_distribution}) */
	private static final int CODE_LENGTH = 20;
	private static final int NAME_LENGTH = 200;
	private static final int SYMBOL_LENGTH = 30;
	private static final int MARKET_LENGTH = 50;
	private static final int RATE_PRECISION = 10;
	private static final int RATE_SCALE = 6;
	private static final int AMOUNT_PRECISION = 20;
	private static final int AMOUNT_SCALE = 2;
	private static final int UNIT_SCALE = 4;
	private static final int TICKER_LENGTH = 6;

	/** 상위 10종목 스냅샷 행 수 */
	private static final int TOP_LIMIT = 10;

	/**
	 * 이름에 들어 있으면 현금·파생 행으로 보는 말(field-mapping.md 전체 구성종목). '선물'은 넣지 않는다: 순위가 있고 이름에 '선물'이 든 행은 상장
	 * ETF·ETN이었고, 선물 계약 행은 순위가 없어 순위로 가린다(2026-12-14 실측 C15).
	 */
	private static final List<String> CASH_OR_DERIVATIVE_WORDS = List.of("현금", "설정현금액");

	private EtfroProductDetailParser() {
		// 인스턴스를 만들지 않는다
	}

	public static EtfroProductDetail parse(JsonNode response) {
		JsonNode holdings = response.path("holdings");
		JsonNode items = holdings.path("items");
		JsonNode top = holdings.path("top");
		return new EtfroProductDetail(
			EtfroProductParser.text(response.path("code"), TICKER_LENGTH),
			EtfroProductParser.date(response.path("as_of")),
			EtfroProductParser.date(holdings.path("as_of")),
			fee(response.path("fees_pct")),
			shape(items),
			shape(top),
			holdings(items),
			topHoldings(top),
			distributions(response.path("distributions").path("recent")));
	}

	private static ListShape shape(JsonNode node) {
		if (!node.isArray()) {
			return ListShape.MISSING;
		}
		return node.isEmpty() ? ListShape.EMPTY : ListShape.PRESENT;
	}

	private static Fee fee(JsonNode fees) {
		JsonNode componentsNode = fees.path("components");
		Map<String, BigDecimal> components = null;
		if (componentsNode.isObject()) {
			components = new LinkedHashMap<>();
			for (Map.Entry<String, JsonNode> entry : componentsNode.properties()) {
				components.put(entry.getKey(), rate(entry.getValue()));
			}
		}
		return new Fee(rate(fees.path("ter_excluding_other_costs")), rate(fees.path("ter")),
			rate(fees.path("trading_cost")), components);
	}

	/**
	 * 순위가 있는 행은 ETFro 순위를 쓰고, 순위가 없는 행은 그 뒤에 원래 순서대로 붙인다. 순위가 없는 행은 {@code holdings.count} 밖의 비중 없는 행이라 현금·파생
	 * 행으로 본다(2026-12-14 실측). ETFro 순위가 겹치면 키를 지킬 수 없어 순위가 있는 행을 원래 순서로 다시 매기고, 순위 없는 행은 그 뒤에 붙인다.
	 */
	private static List<Holding> holdings(JsonNode items) {
		if (!items.isArray()) {
			return List.of();
		}
		List<JsonNode> ranked = new ArrayList<>();
		List<JsonNode> unranked = new ArrayList<>();
		Set<Integer> ranks = new HashSet<>();
		boolean repeated = false;
		for (JsonNode row : items) {
			Integer rank = rank(row);
			if (rank == null) {
				unranked.add(row);
			} else {
				repeated |= !ranks.add(rank);
				ranked.add(row);
			}
		}
		List<Holding> result = new ArrayList<>();
		int last = 0;
		if (repeated) {
			// 순위가 있는 행은 원래 순서대로 1부터 다시 매긴다. 순위 없는 행은 그래도 그 뒤에 붙인다
			for (JsonNode row : ranked) {
				result.add(holding(row, ++last, false));
			}
		} else {
			ranked.sort(Comparator.comparing(EtfroProductDetailParser::rank));
			for (JsonNode row : ranked) {
				last = rank(row);
				result.add(holding(row, last, false));
			}
		}
		for (JsonNode row : unranked) {
			result.add(holding(row, ++last, true));
		}
		return result;
	}

	private static Holding holding(JsonNode row, int rank, boolean unranked) {
		String name = EtfroProductParser.text(row.path("name"), NAME_LENGTH);
		String code = EtfroProductParser.text(row.path("code"), CODE_LENGTH);
		boolean cashOrDerivative = unranked || code == null
			|| name != null && CASH_OR_DERIVATIVE_WORDS.stream().anyMatch(name::contains);
		return new Holding(rank, name, EtfroProductParser.text(row.path("name_ko"), NAME_LENGTH),
			EtfroProductParser.text(row.path("symbol"), SYMBOL_LENGTH), code,
			EtfroProductParser.text(row.path("market"), MARKET_LENGTH), rate(row.path("weight_pct")),
			EtfroProductParser.roundedDecimal(row.path("evaluation_price"), AMOUNT_PRECISION, AMOUNT_SCALE),
			EtfroProductParser.roundedDecimal(row.path("unit1_cu_stocks"), AMOUNT_PRECISION, UNIT_SCALE),
			cashOrDerivative);
	}

	/** 순위가 있는 행만 순위 순으로 최대 10개. 순위가 겹치면 앞의 행만 쓴다 */
	private static List<TopHolding> topHoldings(JsonNode top) {
		if (!top.isArray()) {
			return List.of();
		}
		Map<Integer, TopHolding> byRank = new LinkedHashMap<>();
		for (JsonNode row : top) {
			Integer rank = rank(row);
			if (rank != null && !byRank.containsKey(rank)) {
				byRank.put(rank, new TopHolding(rank, EtfroProductParser.text(row.path("name"), NAME_LENGTH),
					EtfroProductParser.text(row.path("code"), CODE_LENGTH), rate(row.path("weight_pct"))));
			}
		}
		return byRank.values().stream().sorted(Comparator.comparingInt(TopHolding::rank)).limit(TOP_LIMIT).toList();
	}

	/** 지급기준일이 없는 행은 키가 없어 뺀다. 같은 지급기준일이 다시 나오면 앞의 행만 쓴다 */
	private static List<Distribution> distributions(JsonNode recent) {
		if (!recent.isArray()) {
			return List.of();
		}
		Map<LocalDate, Distribution> byDate = new LinkedHashMap<>();
		for (JsonNode row : recent) {
			LocalDate recordDate = EtfroProductParser.date(row.path("payment_ymd"));
			if (recordDate != null && !byDate.containsKey(recordDate)) {
				byDate.put(recordDate, new Distribution(recordDate, EtfroProductParser.date(row.path("actual_ymd")),
					EtfroProductParser.roundedDecimal(row.path("distribution"), AMOUNT_PRECISION, AMOUNT_SCALE)));
			}
		}
		return List.copyOf(byDate.values());
	}

	/** 1 이상의 정수 순위만 읽는다 */
	private static Integer rank(JsonNode row) {
		Integer rank = EtfroProductParser.integer(row.path("rank"));
		return rank == null || rank < 1 ? null : rank;
	}

	private static BigDecimal rate(JsonNode node) {
		return EtfroProductParser.roundedDecimal(node, RATE_PRECISION, RATE_SCALE);
	}
}
