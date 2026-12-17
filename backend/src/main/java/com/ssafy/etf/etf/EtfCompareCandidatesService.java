package com.ssafy.etf.etf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 비교 후보 ETF 조회 (CMP-03). 같은 지수 ETF는 SQL이 고르고 정렬한다. 주요 종목 겹침 ETF는 SQL이 대상 ETF마다 상위 10개 중 기준 ETF와
 * code가 같은 종목을 주고, 개수 세기·정렬·종목명 고르기는 여기서 한다. 공통 제외(자기 자신·상장폐지·추종 배수 다름이나 미확인)는 SQL이 한다.
 */
@Service
public class EtfCompareCandidatesService {

	/** 목록마다 보여 주는 최대 행 수 */
	static final int LIMIT = 3;
	/** 주요 종목 수. 현금·파생 행을 뺀 순위 순 상위 N개 */
	static final int TOP_HOLDINGS = 10;
	/** 주요 종목 겹침 ETF가 되는 최소 같은 종목 수 */
	static final int MIN_OVERLAP = 3;
	/** 이유 문구에 쓰는 겹친 종목명 수 */
	static final int OVERLAP_NAMES = 2;

	private static final Comparator<HoldingOverlapCandidate> OVERLAP_ORDER = Comparator
		.comparingInt(HoldingOverlapCandidate::overlapCount).reversed()
		.thenComparing(HoldingOverlapCandidate::netAssets, Comparator.nullsLast(Comparator.reverseOrder()))
		.thenComparing(HoldingOverlapCandidate::ticker);

	private final CompareCandidatesMapper mapper;

	public EtfCompareCandidatesService(CompareCandidatesMapper mapper) {
		this.mapper = mapper;
	}

	@Transactional(readOnly = true)
	public EtfCompareCandidatesResponse get(String ticker) {
		CompareBaseRow base = mapper.findBase(ticker);
		if (base == null) {
			throw new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "종목코드 " + ticker + "인 ETF가 없습니다.");
		}
		// 추종 배수가 미확인이면 같은 배수인 ETF를 알 수 없어 후보가 없다
		if (base.delisted() || base.yieldMultiple() == null) {
			return new EtfCompareCandidatesResponse(List.of(), List.of());
		}
		List<SameIndexCandidate> sameIndex = sameIndex(base);
		Set<String> sameIndexTickers = new HashSet<>();
		sameIndex.forEach(candidate -> sameIndexTickers.add(candidate.ticker()));
		// 화면에 보이는 3개만이 아니라 같은 지수 ETF 전부를 겹침 목록에서 뺀다
		return new EtfCompareCandidatesResponse(sameIndex.stream().limit(LIMIT).toList(),
			holdingOverlap(base, sameIndexTickers));
	}

	/** 같은 지수 ETF 전부를 순서대로. KRX 지수명끼리, KRX 지수명이 없으면 ETFro 지수명끼리 비교한다. 두 출처를 섞지 않는다 */
	private List<SameIndexCandidate> sameIndex(CompareBaseRow base) {
		boolean krx = hasText(base.indexNameKrx());
		String indexName = krx ? base.indexNameKrx() : base.indexNameEtfro();
		if (!hasText(indexName)) {
			return List.of();
		}
		return mapper.findSameIndex(base.ticker(), base.yieldMultiple(), krx, indexName).stream()
			.map(row -> new SameIndexCandidate(row.ticker(), row.name(), row.indexName(),
				EtfRowValues.ratio(row.totalFee()), row.netAssets(), row.yieldMultiple()))
			.toList();
	}

	/** 같은 지수 ETF는 모두 뺀다. 기준 ETF의 주요 종목이 3개 미만이면 목록을 만들지 않는다 */
	private List<HoldingOverlapCandidate> holdingOverlap(CompareBaseRow base, Set<String> sameIndexTickers) {
		Map<String, String> baseHoldings = new LinkedHashMap<>();
		for (CompareTopHoldingRow holding : mapper.findTopHoldings(base.ticker(), TOP_HOLDINGS)) {
			baseHoldings.putIfAbsent(holding.code(), holding.displayName());
		}
		if (baseHoldings.size() < MIN_OVERLAP) {
			return List.of();
		}
		Map<String, List<HoldingOverlapRow>> byTicker = new LinkedHashMap<>();
		for (HoldingOverlapRow row : mapper.findHoldingOverlaps(base.ticker(), base.yieldMultiple(),
			new ArrayList<>(baseHoldings.keySet()), TOP_HOLDINGS)) {
			if (!sameIndexTickers.contains(row.ticker())) {
				byTicker.computeIfAbsent(row.ticker(), key -> new ArrayList<>()).add(row);
			}
		}
		return byTicker.values().stream()
			.map(rows -> candidate(rows, baseHoldings))
			.filter(candidate -> candidate.overlapCount() >= MIN_OVERLAP)
			.sorted(OVERLAP_ORDER)
			.limit(LIMIT)
			.toList();
	}

	private static HoldingOverlapCandidate candidate(List<HoldingOverlapRow> rows, Map<String, String> baseHoldings) {
		Set<String> codes = new LinkedHashSet<>();
		rows.forEach(row -> codes.add(row.code()));
		List<String> names = baseHoldings.entrySet().stream()
			.filter(holding -> codes.contains(holding.getKey()))
			.map(Map.Entry::getValue)
			// 이유 문구에 이름을 써야 하므로 이름이 없는 종목은 건너뛴다. 겹친 개수에는 센다
			.filter(Objects::nonNull)
			.limit(OVERLAP_NAMES)
			.toList();
		HoldingOverlapRow first = rows.get(0);
		return new HoldingOverlapCandidate(first.ticker(), first.name(), codes.size(), names,
			EtfRowValues.ratio(first.totalFee()), first.netAssets());
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
