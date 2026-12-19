package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * 공개된 구성종목으로 대상 기업 후보를 고른다 (UPD-07 보충 '대상 기업'). DB를 읽지 않는 계산이다.
 * <ul>
 *   <li>국내: 미국 거래소·해외가 아닌 행의 6자리 종목코드. 우선주는 앞 5자리 + '0'인 본주 코드로 잇는다.</li>
 *   <li>미국: 시장이 미국 거래소인 행의 티커. '.'은 '-'로 바꾼다.</li>
 *   <li>뺀다: ETF가 담은 국내 ETF, ISIN만 있는 종목, 미국 밖 해외 기업. 이름으로 맞추지 않는다. 미국 상장 ETF는 표시하는 값이 없어
 *   여기서 거르지 못한다. SEC 티커 목록에 없는 ETF는 연결되지 않아 빠지고, 목록에 CIK가 있는 신탁형 ETF는 대상이 될 수 있다(data-pipeline.md 구현 메모).</li>
 *   <li>같은 ETF 안에서 같은 기업으로 이어지는 행의 비중을 더해 5% 이상이면 후보다. ETF끼리는 더하지 않는다. 미국은 같은 CIK의 티커(주식 종류만 다른 것)를
 *   한 기업으로 더한다(CIK는 연결표에서 찾는다, {@link UpdateTargetService}).</li>
 * </ul>
 */
public final class UpdateTargetJudge {

	/** 대상 기업 비중 기준(퍼센트) */
	public static final BigDecimal TARGET_WEIGHT = new BigDecimal("5");

	private static final Set<String> US_MARKETS = Set.of("해외(뉴욕)", "해외(나스닥)", "해외(미국 기타)");
	private static final String OVERSEAS_PREFIX = "해외";
	private static final Pattern DOMESTIC_CODE = Pattern.compile("[0-9A-Z]{6}");
	private static final Pattern US_TICKER = Pattern.compile("[A-Z][A-Z0-9.\\-]{0,9}");

	private UpdateTargetJudge() {
		// 인스턴스를 만들지 않는다
	}

	/** 비중 합이 5% 이상인 기업. 연결표에 있는지는 보지 않는다 */
	public static Set<UpdateCompanyRef> candidates(List<UpdateHoldingRow> rows, Set<String> etfTickers) {
		return candidates(rows, etfTickers, Function.identity());
	}

	/**
	 * 비중 합이 5% 이상인 기업. {@code sameCompany}가 같은 값을 주는 종목은 한 기업으로 더한다(미국은 같은 CIK의 주식 종류별 티커).
	 * 한 기업으로 더해 5% 이상이면 그 기업의 종목을 모두 돌려준다.
	 */
	public static Set<UpdateCompanyRef> candidates(List<UpdateHoldingRow> rows, Set<String> etfTickers,
		Function<UpdateCompanyRef, ?> sameCompany) {
		Map<String, Map<Object, BigDecimal>> weights = new HashMap<>();
		Map<Object, Set<UpdateCompanyRef>> members = new HashMap<>();
		for (UpdateHoldingRow row : rows) {
			if (row.weight() == null) {
				continue;
			}
			toCompany(row.code(), row.market(), etfTickers).ifPresent(company -> {
				Object key = sameCompany.apply(company);
				members.computeIfAbsent(key, k -> new HashSet<>()).add(company);
				weights.computeIfAbsent(row.etfTicker(), etf -> new HashMap<>()).merge(key, row.weight(),
					BigDecimal::add);
			});
		}
		Set<UpdateCompanyRef> candidates = new HashSet<>();
		weights.values().forEach(byCompany -> byCompany.forEach((key, sum) -> {
			if (sum.compareTo(TARGET_WEIGHT) >= 0) {
				candidates.addAll(members.get(key));
			}
		}));
		return candidates;
	}

	/**
	 * 그 시장({@code market})에서 연결표에 없는 종목({@code unlinked})이 연결된 뒤 후보가 될 수 있는지. 연결 전에는 어느 기업과
	 * 같은지 모르므로 가장 크게 잡는다: 한 ETF 안의 연결 안 된 종목 비중을 모두 더하고, 같은 ETF에서 가장 큰 연결된 기업의 비중을 더해 5%
	 * 이상이면 그렇다.
	 */
	public static boolean mayBecomeCandidate(List<UpdateHoldingRow> rows, Set<String> etfTickers, CompanyMarket market,
		Function<UpdateCompanyRef, ?> sameCompany, Predicate<UpdateCompanyRef> unlinked) {
		Map<String, BigDecimal> unlinkedSums = new HashMap<>();
		Map<String, Map<Object, BigDecimal>> linkedWeights = new HashMap<>();
		for (UpdateHoldingRow row : rows) {
			if (row.weight() == null) {
				continue;
			}
			// 다른 시장의 기업은 이 시장의 목록을 다시 받아도 더해지지 않는다
			toCompany(row.code(), row.market(), etfTickers).filter(company -> company.market() == market)
				.ifPresent(company -> {
					if (unlinked.test(company)) {
						unlinkedSums.merge(row.etfTicker(), row.weight(), BigDecimal::add);
					} else {
						linkedWeights.computeIfAbsent(row.etfTicker(), etf -> new HashMap<>())
							.merge(sameCompany.apply(company), row.weight(), BigDecimal::add);
					}
				});
		}
		return unlinkedSums.entrySet().stream().anyMatch(entry -> {
			BigDecimal largestLinked = linkedWeights.getOrDefault(entry.getKey(), Map.of()).values().stream()
				.max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
			return entry.getValue().add(largestLinked).compareTo(TARGET_WEIGHT) >= 0;
		});
	}

	/** 구성종목 한 행이 이어지는 기업. 뺄 종목이면 비어 있다 */
	static Optional<UpdateCompanyRef> toCompany(String code, String market, Set<String> etfTickers) {
		if (code == null || code.isBlank()) {
			return Optional.empty();
		}
		String trimmed = code.trim().toUpperCase(Locale.ROOT);
		if (market != null && US_MARKETS.contains(market.trim())) {
			return US_TICKER.matcher(trimmed).matches()
				? Optional.of(new UpdateCompanyRef(CompanyMarket.US, normalizeUsTicker(trimmed)))
				: Optional.empty();
		}
		if (market != null && market.trim().startsWith(OVERSEAS_PREFIX)) {
			return Optional.empty();
		}
		if (!DOMESTIC_CODE.matcher(trimmed).matches() || etfTickers.contains(trimmed)) {
			return Optional.empty();
		}
		return Optional.of(new UpdateCompanyRef(CompanyMarket.KR, commonShareCode(trimmed)));
	}

	/** 우선주 종목코드를 본주 코드로 바꾼다. 본주는 그대로다 */
	static String commonShareCode(String code) {
		return code.substring(0, 5) + "0";
	}

	/** SEC 티커 목록과 맞추도록 '.'을 '-'로 바꾼다(BRK.B → BRK-B) */
	static String normalizeUsTicker(String ticker) {
		return ticker.trim().toUpperCase(Locale.ROOT).replace('.', '-');
	}
}
