package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 요청 때 공개된 구성종목으로 기업 비중과 담은 ETF 수를 센다 (UPD-03·UPD-04·UPD-07 보충 '대상 기업'). DB를 읽지 않는 계산이다.
 * <ul>
 *   <li>상장 중인 ETF의 현금·파생이 아닌 행만 받는다. 그래서 상장폐지 ETF는 어느 기업도 담지 않은 것으로 센다.</li>
 *   <li>같은 ETF 안에서 같은 기업으로 이어지는 행을 더한다. 국내는 본주와 우선주({@link UpdateTargetJudge}), 미국은 같은 CIK의
 *   티커다.</li>
 *   <li>기업 연결표에 있는 기업만 센다.</li>
 * </ul>
 */
final class UpdateHoldingIndex {

	/** 기업 비중 기준(퍼센트). 대상 기업 판정과 같다 */
	static final BigDecimal LINK_WEIGHT = UpdateTargetJudge.TARGET_WEIGHT;

	/**
	 * 한 ETF가 한 기업을 담은 비중.
	 *
	 * @param weight 퍼센트
	 */
	record EtfWeight(String ticker, String name, BigDecimal weight) {
	}

	private static final Comparator<EtfWeight> HEAVIEST_FIRST = Comparator.comparing(EtfWeight::weight)
		.reversed().thenComparing(EtfWeight::ticker);

	/** 기업 묶음 키 → ETF 종목코드 → 비중 합 */
	private final Map<String, Map<String, BigDecimal>> weights;
	private final Map<String, String> etfNames;

	private UpdateHoldingIndex(Map<String, Map<String, BigDecimal>> weights, Map<String, String> etfNames) {
		this.weights = weights;
		this.etfNames = etfNames;
	}

	static UpdateHoldingIndex of(List<UpdateHoldingWeightRow> rows, List<UpdateCompany> companies) {
		Map<UpdateCompanyRef, String> groups = new HashMap<>();
		for (UpdateCompany company : companies) {
			groups.put(new UpdateCompanyRef(company.market(), company.companyKey()),
				group(company.market(), company.companyKey(), company.cik()));
		}
		Map<String, Map<String, BigDecimal>> weights = new HashMap<>();
		Map<String, String> etfNames = new HashMap<>();
		for (UpdateHoldingWeightRow row : rows) {
			etfNames.put(row.etfTicker(), row.etfName());
			if (row.weight() == null) {
				continue;
			}
			// ETF가 담은 ETF는 조회 SQL이 뺀다
			UpdateTargetJudge.toCompany(row.code(), row.market(), Set.of())
				.map(groups::get)
				.ifPresent(group -> weights.computeIfAbsent(group, key -> new HashMap<>())
					.merge(row.etfTicker(), row.weight(), BigDecimal::add));
		}
		return new UpdateHoldingIndex(weights, etfNames);
	}

	/** 기업 묶음 키. 미국은 CIK가 같으면 한 기업이다. CIK는 앞의 0을 떼고 쓴다({@link #normalizeCik}) */
	static String group(CompanyMarket market, String companyKey, String cik) {
		if (market == CompanyMarket.US && cik != null && !cik.isBlank()) {
			return "CIK:" + normalizeCik(cik);
		}
		return market + ":" + companyKey;
	}

	/** CIK를 비교할 수 있게 앞의 0을 뗀다({@code 0000320193} → {@code 320193}). SEC 목록과 원문 링크의 자릿수가 달라도 같게 본다 */
	static String normalizeCik(String cik) {
		return cik.strip().replaceFirst("^0+(?=\\d)", "");
	}

	/** 그 ETF 안 그 기업의 비중(퍼센트). 담지 않았으면 0 */
	BigDecimal weight(String etfTicker, String group) {
		return weights.getOrDefault(group, Map.of()).getOrDefault(etfTicker, BigDecimal.ZERO);
	}

	/** 그 기업 비중이 5% 이상인 상장 중인 국내 ETF 수(담은 ETF 수) */
	int holdingEtfCount(String group) {
		return (int)weights.getOrDefault(group, Map.of()).values().stream()
			.filter(weight -> weight.compareTo(LINK_WEIGHT) >= 0).count();
	}

	/** 그 기업을 가장 많이 담은 상장 중인 ETF. 담은 ETF 수와 같은 범위(5% 이상)에서 고르고, 비중이 같으면 종목코드가 앞선 것이다 */
	Optional<EtfWeight> heaviestHolder(String group) {
		return weights.getOrDefault(group, Map.of()).entrySet().stream()
			.filter(entry -> entry.getValue().compareTo(LINK_WEIGHT) >= 0)
			.map(entry -> new EtfWeight(entry.getKey(), etfNames.get(entry.getKey()), entry.getValue()))
			.min(HEAVIEST_FIRST);
	}

	/** 그 ETF들 중 그 기업 비중이 5% 이상인 것. 비중이 큰 순이다 */
	List<EtfWeight> holdersAmong(String group, List<String> etfTickers) {
		return etfTickers.stream()
			.map(ticker -> new EtfWeight(ticker, etfNames.get(ticker), weight(ticker, group)))
			.filter(holder -> holder.weight().compareTo(LINK_WEIGHT) >= 0)
			.sorted(HEAVIEST_FIRST)
			.toList();
	}

	/** 그 ETF에 비중 5% 이상인 공시 대상 기업이 있는지. 없으면 기업 공시가 나오지 않는다('ETF 변경 소식만 보여요') */
	boolean hasLinkedCompany(String etfTicker) {
		return weights.values().stream()
			.anyMatch(byEtf -> byEtf.getOrDefault(etfTicker, BigDecimal.ZERO).compareTo(LINK_WEIGHT) >= 0);
	}
}
