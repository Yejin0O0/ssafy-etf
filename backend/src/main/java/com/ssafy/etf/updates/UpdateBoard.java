package com.ssafy.etf.updates;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * ETF 소식 화면과 소식 상세를 만든다 (UPD-02~05). DB를 읽지 않는 계산이다. 소식은 화면에 보일 수 있는 것({@code EXPLAINED}·
 * {@code FALLBACK})만 받는다.
 * <ul>
 *   <li>기업 공시를 관심 ETF와 잇는 판정은 상장 중인 관심 ETF만 본다. 상장폐지 ETF는 구성종목을 셀 때 빠진다({@link UpdateHoldingIndex}).</li>
 *   <li>SEC 공시는 접수 당시 CIK(원문 링크에 든 값)가 연결 행의 지금 CIK와 같을 때만 그 기업에 잇는다. 미국 티커가 다른 CIK로 바뀌면 예전 공시가
 *   새 기업에 붙지 않게 하려는 것이다. 잇지 못한 공시는 담은 ETF 수가 0인 공시처럼 상세만 열린다.</li>
 *   <li>목록에는 최신 정정본만 보인다. 정정된 원 공시는 상세만 열린다.</li>
 * </ul>
 */
final class UpdateBoard {

	/** '최근 7일'은 오늘과 그 앞 6일이다 */
	static final int RECENT_DAYS = 7;
	/** 해설과 원문 발췌는 발표일에서 90일 뒤 지운다 */
	static final int RETENTION_DAYS = 90;

	private static final ZoneOffset KOREA_OFFSET = ZoneOffset.ofHours(9);
	private static final String LLM = "LLM";
	private static final Pattern SEC_CIK = Pattern.compile("/edgar/data/0*(\\d+)/");

	/** 발표일 늦은 순 → 발표 시각 늦은 순(시각이 없으면 그날 맨 뒤) → ID 큰 순 (UPD-04) */
	static final Comparator<UpdateViewRow> LATEST_FIRST = Comparator
		.comparing(UpdateViewRow::publishedDate, Comparator.reverseOrder())
		.thenComparing(UpdateViewRow::publishedAt, Comparator.nullsLast(Comparator.reverseOrder()))
		.thenComparing(UpdateViewRow::id, Comparator.reverseOrder());

	/** 상단 카드에서 순위 값이 같을 때: 발표일 늦은 순 → ID 큰 순 (UPD-02 보충). 발표 시각은 보지 않는다 */
	static final Comparator<UpdateViewRow> HEADLINE_TIE = Comparator
		.comparing(UpdateViewRow::publishedDate, Comparator.reverseOrder())
		.thenComparing(UpdateViewRow::id, Comparator.reverseOrder());

	/** 관심 ETF 묶음에 들어가는 ETF 자체 변화(UPD-03 보충). 신규 상장은 넣지 않는다 */
	private static final Set<UpdateType> INTEREST_ETF_TYPES = EnumSet.of(UpdateType.DISTRIBUTION,
		UpdateType.FEE_CHANGE, UpdateType.INDEX_CHANGE, UpdateType.NAME_CHANGE, UpdateType.DELISTING);
	/** 회원 상단 카드 ①: 관심 ETF의 상장폐지·기초지수 변경·보수 변경 */
	private static final Set<UpdateType> HEADLINE_ETF_TYPES = EnumSet.of(UpdateType.DELISTING,
		UpdateType.INDEX_CHANGE, UpdateType.FEE_CHANGE);
	/** 전체 소식에 넣지 않는다(UPD-04) */
	private static final Set<UpdateType> MARKET_EXCLUDED = EnumSet.of(UpdateType.DISTRIBUTION,
		UpdateType.NAME_CHANGE);
	/** 전체 소식에서 주·유형별로 묶는다(UPD-04) */
	private static final Set<UpdateType> WEEK_GROUPED = EnumSet.of(UpdateType.LISTING, UpdateType.DELISTING);

	private final LocalDate today;
	private final UpdateHoldingIndex index;
	/** 비회원은 {@code null} */
	private final List<UpdateInterestEtfRow> interestEtfs;
	private final UpdateExplanationReader explanationReader;

	/**
	 * @param interestEtfs 회원의 관심 ETF(관심 ETF로 담은 순). 비회원은 {@code null}
	 */
	UpdateBoard(LocalDate today, UpdateHoldingIndex index, List<UpdateInterestEtfRow> interestEtfs,
		UpdateExplanationReader explanationReader) {
		this.today = today;
		this.index = index;
		this.interestEtfs = interestEtfs == null ? null : List.copyOf(interestEtfs);
		this.explanationReader = explanationReader;
	}

	/** 최근 7일의 첫날 */
	static LocalDate recentStart(LocalDate today) {
		return today.minusDays(RECENT_DAYS - 1);
	}

	/**
	 * 소식이 이어지는 기업 묶음 키({@link UpdateHoldingIndex#group}). 기업 공시가 아니거나 기업과 잇지 못하면 {@code null}이다.
	 */
	static String companyGroup(UpdateViewRow row) {
		if (row.targetKind() != UpdateTargetKind.COMPANY || row.companyKey() == null || row.companyMarket() == null) {
			return null;
		}
		if (row.companyMarket() == CompanyMarket.US) {
			if (row.companyCik() == null) {
				return null;
			}
			String filedCik = filedCik(row.sourceUrl());
			if (filedCik != null && !filedCik.equals(UpdateHoldingIndex.normalizeCik(row.companyCik()))) {
				return null;
			}
			return UpdateHoldingIndex.group(CompanyMarket.US, row.companyKey(), row.companyCik());
		}
		return UpdateHoldingIndex.group(row.companyMarket(), row.companyKey(), null);
	}

	/** SEC 원문 링크({@code .../edgar/data/{CIK}/...})에 든 접수 당시 CIK. 없으면 {@code null} */
	private static String filedCik(String sourceUrl) {
		if (sourceUrl == null) {
			return null;
		}
		Matcher matcher = SEC_CIK.matcher(sourceUrl);
		return matcher.find() ? UpdateHoldingIndex.normalizeCik(matcher.group(1)) : null;
	}

	// ---------------------------------------------------------------- 상단 카드 (UPD-02)

	UpdateHeadlineResponse headline(List<UpdateViewRow> rows) {
		List<UpdateViewRow> current = current(rows);
		Optional<UpdateViewRow> picked = hasInterestEtfs() ? memberHeadline(current) : guestHeadline(current);
		return picked.map(row -> new UpdateHeadlineResponse(UpdateHeadlineType.UPDATE, detail(row, null), null))
			.orElseGet(() -> new UpdateHeadlineResponse(UpdateHeadlineType.CONCEPT, null,
				UpdateConceptCard.ofWeek(today)));
	}

	private Optional<UpdateViewRow> memberHeadline(List<UpdateViewRow> current) {
		Set<String> interestTickers = interestTickers(false);
		Optional<UpdateViewRow> etfChange = current.stream()
			.filter(row -> row.targetKind() == UpdateTargetKind.ETF && HEADLINE_ETF_TYPES.contains(row.updateType())
				&& interestTickers.contains(row.etfTicker()))
			.min(HEADLINE_TIE);
		if (etfChange.isPresent()) {
			return etfChange;
		}
		Optional<UpdateViewRow> baseRate = latestBaseRate(current);
		if (baseRate.isPresent()) {
			return baseRate;
		}
		List<String> listed = listedInterestTickers();
		Comparator<UpdateViewRow> heaviest = Comparator.comparing(
			(UpdateViewRow row) -> index.holdersAmong(companyGroup(row), listed).getFirst().weight(),
			Comparator.reverseOrder());
		return current.stream()
			.filter(row -> companyGroup(row) != null && !index.holdersAmong(companyGroup(row), listed).isEmpty())
			.min(heaviest.thenComparing(HEADLINE_TIE));
	}

	private Optional<UpdateViewRow> guestHeadline(List<UpdateViewRow> current) {
		Optional<UpdateViewRow> baseRate = latestBaseRate(current);
		if (baseRate.isPresent()) {
			return baseRate;
		}
		Comparator<UpdateViewRow> mostHeld = Comparator.comparing(
			(UpdateViewRow row) -> index.holdingEtfCount(companyGroup(row)), Comparator.reverseOrder());
		return current.stream()
			.filter(row -> holdingEtfCount(row) > 0)
			.min(mostHeld.thenComparing(HEADLINE_TIE));
	}

	private static Optional<UpdateViewRow> latestBaseRate(List<UpdateViewRow> current) {
		return current.stream().filter(row -> row.updateType() == UpdateType.BASE_RATE).min(HEADLINE_TIE);
	}

	// ---------------------------------------------------------------- 내 관심 ETF 소식 (UPD-03)

	/** 비회원은 {@code null} */
	UpdateInterestResponse interest(List<UpdateViewRow> rows) {
		if (interestEtfs == null) {
			return null;
		}
		List<UpdateViewRow> current = current(rows);
		List<GroupDraft> drafts = new ArrayList<>();
		List<UpdateQuietEtfResponse> quiet = new ArrayList<>();
		for (UpdateInterestEtfRow etf : interestEtfs) {
			List<UpdateViewRow> updates = current.stream().filter(row -> belongsTo(row, etf)).sorted(LATEST_FIRST)
				.toList();
			boolean etfChangesOnly = !etf.listed() || !index.hasLinkedCompany(etf.ticker());
			if (!updates.isEmpty()) {
				drafts.add(new GroupDraft(etf, updates, etfChangesOnly));
			} else if (etf.listed()) {
				// 상장폐지된 관심 ETF는 그 ETF의 상장폐지 소식이 7일 안에 있을 때만 보인다
				quiet.add(new UpdateQuietEtfResponse(new UpdateEtfResponse(etf.ticker(), etf.name()), etfChangesOnly));
			}
		}
		List<UpdateInterestGroupResponse> groups = drafts.stream()
			.sorted(Comparator.comparing(draft -> draft.updates().getFirst(), LATEST_FIRST))
			.map(draft -> new UpdateInterestGroupResponse(new UpdateEtfResponse(draft.etf().ticker(),
				draft.etf().name()), draft.updates().stream().map(row -> listItem(row, draft.etf().ticker())).toList(),
				draft.etfChangesOnly()))
			.toList();
		return new UpdateInterestResponse(!interestEtfs.isEmpty(), groups, List.copyOf(quiet));
	}

	private record GroupDraft(UpdateInterestEtfRow etf, List<UpdateViewRow> updates, boolean etfChangesOnly) {
	}

	/** 그 관심 ETF 묶음에 들어가는 소식인지(UPD-03 보충). 기준금리는 넣지 않는다 */
	private boolean belongsTo(UpdateViewRow row, UpdateInterestEtfRow etf) {
		if (!etf.listed()) {
			return row.targetKind() == UpdateTargetKind.ETF && row.updateType() == UpdateType.DELISTING
				&& etf.ticker().equals(row.etfTicker());
		}
		return switch (row.targetKind()) {
			case ETF -> INTEREST_ETF_TYPES.contains(row.updateType()) && etf.ticker().equals(row.etfTicker());
			case COMPANY -> companyGroup(row) != null
				&& index.weight(etf.ticker(), companyGroup(row)).compareTo(UpdateHoldingIndex.LINK_WEIGHT) >= 0;
			case MARKET -> false;
		};
	}

	// ---------------------------------------------------------------- 전체 소식 (UPD-04)

	List<UpdateMarketRowResponse> market(List<UpdateViewRow> rows) {
		List<MarketDraft> drafts = new ArrayList<>();
		Map<WeekKey, List<UpdateViewRow>> weeks = new LinkedHashMap<>();
		for (UpdateViewRow row : current(rows).stream().sorted(LATEST_FIRST).toList()) {
			if (MARKET_EXCLUDED.contains(row.updateType())
				|| row.targetKind() == UpdateTargetKind.COMPANY && holdingEtfCount(row) == 0) {
				continue;
			}
			if (WEEK_GROUPED.contains(row.updateType())) {
				LocalDate monday = row.publishedDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
				weeks.computeIfAbsent(new WeekKey(row.updateType(), monday), key -> new ArrayList<>()).add(row);
			} else {
				drafts.add(new MarketDraft(row.publishedDate(), row.publishedAt(), row.id(),
					new UpdateMarketRowResponse(UpdateMarketRowType.UPDATE, listItem(row), null)));
			}
		}
		weeks.forEach((key, members) -> {
			UpdateViewRow latest = members.getFirst();
			long largestId = members.stream().mapToLong(UpdateViewRow::id).max().orElseThrow();
			List<UpdateEtfResponse> etfs = members.stream()
				.map(row -> new UpdateEtfResponse(row.etfTicker(), row.etfName())).toList();
			drafts.add(new MarketDraft(latest.publishedDate(), null, largestId,
				new UpdateMarketRowResponse(UpdateMarketRowType.WEEK_GROUP, null,
					new UpdateWeekGroupResponse(key.type(), key.monday(), latest.publishedDate(), etfs))));
		});
		return drafts.stream()
			.sorted(Comparator.comparing(MarketDraft::date, Comparator.reverseOrder())
				.thenComparing(MarketDraft::time, Comparator.nullsLast(Comparator.reverseOrder()))
				.thenComparing(MarketDraft::id, Comparator.reverseOrder()))
			.map(MarketDraft::row)
			.toList();
	}

	private record WeekKey(UpdateType type, LocalDate monday) {
	}

	private record MarketDraft(LocalDate date, LocalDateTime time, long id, UpdateMarketRowResponse row) {
	}

	// ---------------------------------------------------------------- 소식 한 건 (UPD-05)

	UpdateListItemResponse listItem(UpdateViewRow row) {
		return listItem(row, null);
	}

	/**
	 * @param groupEtf 내 관심 ETF 소식 묶음의 관심 ETF. 기업 공시의 비중을 그 ETF 안 비중으로 준다(UPD-03 보충). 묶음 밖은 {@code null}
	 */
	private UpdateListItemResponse listItem(UpdateViewRow row, String groupEtf) {
		UpdateExplanationResponse explanation = explanation(row);
		RelatedEtfInfoResponse related = row.targetKind() == UpdateTargetKind.COMPANY ? companyInfo(row, groupEtf)
			: relatedEtfInfo(row);
		return new UpdateListItemResponse(row.id(), row.source(), row.updateType(), title(row), row.publishedDate(),
			publishedAt(row), aiExplained(row, explanation), explanation == null ? null : explanation.summary(),
			row.isCorrection(), related);
	}

	/**
	 * @param correctedBy 이 소식을 정정한 최신 정정본 ID. 정정되지 않았으면 {@code null}
	 */
	UpdateDetailResponse detail(UpdateViewRow row, Long correctedBy) {
		boolean expired = row.publishedDate().isBefore(today.minusDays(RETENTION_DAYS));
		UpdateExplanationResponse explanation = expired ? null : explanation(row);
		boolean fallback = !expired && explanation == null;
		return new UpdateDetailResponse(row.id(), row.source(), row.updateType(), title(row), row.publishedDate(),
			publishedAt(row), aiExplained(row, explanation), row.sourceUrl(), row.isCorrection(), correctedBy,
			fallback, expired, explanation, expired ? null : relatedEtfInfo(row),
			expired || fallback ? null : nextAction(row));
	}

	RelatedEtfInfoResponse relatedEtfInfo(UpdateViewRow row) {
		return switch (row.targetKind()) {
			case MARKET -> null;
			case ETF -> new RelatedEtfInfoResponse(RelatedEtfInfoType.ETF,
				new UpdateEtfResponse(row.etfTicker(), row.etfName()), null, null, null,
				interestEtfs != null && interestTickers(false).contains(row.etfTicker()));
			case COMPANY -> companyInfo(row, null);
		};
	}

	/**
	 * @param groupEtf 이 관심 ETF 안 비중을 준다. {@code null}이면 비중이 가장 큰 관심 ETF다(상단 카드·전체 소식·상세)
	 */
	private RelatedEtfInfoResponse companyInfo(UpdateViewRow row, String groupEtf) {
		String group = companyGroup(row);
		int holdingEtfCount = group == null ? 0 : index.holdingEtfCount(group);
		List<UpdateHoldingIndex.EtfWeight> holders = interestHolders(group);
		if (!holders.isEmpty()) {
			UpdateHoldingIndex.EtfWeight top = holders.stream().filter(holder -> holder.ticker().equals(groupEtf))
				.findFirst().orElse(holders.getFirst());
			return new RelatedEtfInfoResponse(RelatedEtfInfoType.INTEREST_HOLDING,
				new UpdateEtfResponse(top.ticker(), top.name()), top.weight().movePointLeft(2), holders.size(),
				holdingEtfCount, null);
		}
		return new RelatedEtfInfoResponse(RelatedEtfInfoType.HOLDING_ETF_COUNT, null, null, null, holdingEtfCount,
			null);
	}

	/** 담은 ETF 수가 0인 기업 공시는 이을 ETF가 없어 다음 행동이 없다 */
	UpdateNextActionResponse nextAction(UpdateViewRow row) {
		return switch (row.targetKind()) {
			case MARKET -> new UpdateNextActionResponse(UpdateNextActionType.BASE_RATE_CONCEPT, null);
			case ETF -> new UpdateNextActionResponse(row.updateType() == UpdateType.DELISTING
				? UpdateNextActionType.DELISTING_GUIDE : UpdateNextActionType.ETF_DETAIL,
				new UpdateEtfResponse(row.etfTicker(), row.etfName()));
			case COMPANY -> {
				String group = companyGroup(row);
				List<UpdateHoldingIndex.EtfWeight> holders = interestHolders(group);
				Optional<UpdateHoldingIndex.EtfWeight> target = holders.isEmpty()
					? Optional.ofNullable(group).flatMap(index::heaviestHolder)
					: Optional.of(holders.getFirst());
				yield target.map(etf -> new UpdateNextActionResponse(UpdateNextActionType.ETF_HOLDINGS,
					new UpdateEtfResponse(etf.ticker(), etf.name()))).orElse(null);
			}
		};
	}

	// ---------------------------------------------------------------- 공통

	/** 목록에 보일 소식: 최근 7일 안이고 더 새 정정본이 없는 것 */
	private List<UpdateViewRow> current(List<UpdateViewRow> rows) {
		LocalDate start = recentStart(today);
		return rows.stream()
			.filter(row -> !row.superseded() && !row.publishedDate().isBefore(start)
				&& !row.publishedDate().isAfter(today))
			.toList();
	}

	private int holdingEtfCount(UpdateViewRow row) {
		String group = companyGroup(row);
		return group == null ? 0 : index.holdingEtfCount(group);
	}

	/** 그 기업을 5% 이상 담은 상장 중인 관심 ETF. 비중이 큰 순이다. 비회원·기업과 잇지 못한 공시는 비어 있다 */
	private List<UpdateHoldingIndex.EtfWeight> interestHolders(String group) {
		if (group == null || interestEtfs == null) {
			return List.of();
		}
		return index.holdersAmong(group, listedInterestTickers());
	}

	private boolean hasInterestEtfs() {
		return interestEtfs != null && !interestEtfs.isEmpty();
	}

	private Set<String> interestTickers(boolean listedOnly) {
		if (interestEtfs == null) {
			return Set.of();
		}
		return interestEtfs.stream().filter(etf -> !listedOnly || etf.listed()).map(UpdateInterestEtfRow::ticker)
			.collect(Collectors.toSet());
	}

	private List<String> listedInterestTickers() {
		return interestTickers(true).stream().sorted().toList();
	}

	private UpdateExplanationResponse explanation(UpdateViewRow row) {
		if (row.status() == UpdateStatus.FALLBACK) {
			return null;
		}
		return explanationReader.read(row.id(), row.explanationContent());
	}

	private static boolean aiExplained(UpdateViewRow row, UpdateExplanationResponse explanation) {
		return explanation != null && LLM.equals(row.generator());
	}

	private static String title(UpdateViewRow row) {
		boolean linked = row.targetKind() != UpdateTargetKind.COMPANY || companyGroup(row) != null;
		return UpdateTitle.of(row, linked ? row.companyName() : null);
	}

	private static OffsetDateTime publishedAt(UpdateViewRow row) {
		return row.publishedAt() == null ? null
			: row.publishedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KOREA_OFFSET);
	}
}
