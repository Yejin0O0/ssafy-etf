package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;

import tools.jackson.databind.json.JsonMapper;

/**
 * ETF 소식 화면과 소식 상세를 조회한다 (UPD-01~05). 요청 중에는 외부 API와 LLM을 부르지 않고 저장된 소식·해설과 공개된 구성종목만 읽는다
 * ({@link UpdateQueryMapper}, ADR 0038). 비중과 담은 ETF 수는 요청 때 계산한다.
 */
@Service
public class UpdateQueryService {

	/** 정정본을 거꾸로 따라가는 최대 단계. 정정이 이보다 길게 이어지지 않는다 */
	static final int MAX_CORRECTION_DEPTH = 10;

	private static final ZoneOffset KOREA_OFFSET = ZoneOffset.ofHours(9);

	private final UpdateQueryMapper mapper;
	private final Clock clock;
	private final UpdateExplanationReader explanationReader;

	public UpdateQueryService(UpdateQueryMapper mapper, Clock clock, JsonMapper jsonMapper) {
		this.mapper = mapper;
		this.clock = clock;
		this.explanationReader = new UpdateExplanationReader(jsonMapper);
	}

	/**
	 * @param memberId 비회원은 {@code null}
	 */
	@Transactional(readOnly = true)
	public UpdatesResponse getUpdates(Long memberId) {
		LocalDate today = today();
		List<UpdateViewRow> rows = mapper.findVisibleBetween(UpdateBoard.recentStart(today), today);
		List<UpdateInterestEtfRow> interestEtfs = memberId == null ? null : mapper.findInterestEtfs(memberId);
		UpdateBoard board = new UpdateBoard(today, index(rows, interestEtfs), interestEtfs, explanationReader);
		return new UpdatesResponse(asOf(), board.headline(rows), board.interest(rows), board.market(rows));
	}

	/**
	 * @param memberId 비회원은 {@code null}
	 */
	@Transactional(readOnly = true)
	public UpdateDetailResponse getUpdate(long updateId, Long memberId) {
		UpdateViewRow row = mapper.findVisible(updateId);
		if (row == null) {
			throw new BusinessException(UpdateErrorCode.UPDATE_NOT_FOUND, "소식을 찾을 수 없습니다.");
		}
		List<UpdateInterestEtfRow> interestEtfs = memberId == null ? null : mapper.findInterestEtfs(memberId);
		UpdateBoard board = new UpdateBoard(today(), index(List.of(row), interestEtfs), interestEtfs,
			explanationReader);
		return board.detail(row, row.superseded() ? latestCorrection(row) : null);
	}

	/** 이 소식을 대신하는 최신 정정본. 정정본이면 같은 원 공시의 정정본 중에서 찾는다(DART 정정본은 모두 원 공시를 가리킨다) */
	private Long latestCorrection(UpdateViewRow row) {
		long root = row.correctsItemId() == null ? row.id() : row.correctsItemId();
		Long latest = null;
		Long next = mapper.findLatestCorrectionId(root);
		for (int depth = 0; next != null && depth < MAX_CORRECTION_DEPTH; depth++) {
			latest = next;
			next = mapper.findLatestCorrectionId(latest);
		}
		return latest == null || latest == row.id() ? null : latest;
	}

	/** 소식의 기업과 상장 중인 관심 ETF에 필요한 구성종목만 읽어 비중을 센다 */
	private UpdateHoldingIndex index(List<UpdateViewRow> rows, List<UpdateInterestEtfRow> interestEtfs) {
		Set<String> krPrefixes = new HashSet<>();
		Set<String> ciks = new HashSet<>();
		for (UpdateViewRow row : rows) {
			if (row.targetKind() != UpdateTargetKind.COMPANY || row.companyKey() == null) {
				continue;
			}
			if (row.companyMarket() == CompanyMarket.KR) {
				krPrefixes.add(row.companyKey().substring(0, Math.min(5, row.companyKey().length())));
			} else if (row.companyCik() != null) {
				ciks.add(row.companyCik());
			}
		}
		// 같은 CIK의 다른 티커(주식 종류만 다른 것)도 한 기업으로 센다(UPD-07 보충 '대상 기업')
		Set<String> usCodes = ciks.isEmpty() ? Set.of()
			: mapper.findCompaniesByCiks(ciks).stream().map(UpdateCompany::companyKey).collect(Collectors.toSet());
		List<String> listedInterest = interestEtfs == null ? List.of()
			: interestEtfs.stream().filter(UpdateInterestEtfRow::listed).map(UpdateInterestEtfRow::ticker).toList();
		if (krPrefixes.isEmpty() && usCodes.isEmpty() && listedInterest.isEmpty()) {
			return UpdateHoldingIndex.of(List.of(), List.of());
		}
		List<UpdateHoldingWeightRow> holdings = mapper.findListedHoldings(listedInterest, krPrefixes, usCodes);
		Set<String> krKeys = new HashSet<>();
		Set<String> usKeys = new HashSet<>();
		for (UpdateHoldingWeightRow holding : holdings) {
			UpdateTargetJudge.toCompany(holding.code(), holding.market(), Set.of())
				.ifPresent(ref -> (ref.market() == CompanyMarket.KR ? krKeys : usKeys).add(ref.companyKey()));
		}
		List<UpdateCompany> companies = krKeys.isEmpty() && usKeys.isEmpty() ? List.of()
			: mapper.findCompaniesByKeys(krKeys, usKeys);
		return UpdateHoldingIndex.of(holdings, companies);
	}

	private OffsetDateTime asOf() {
		LocalDateTime oldest = mapper.findOldestLastSuccessAt(UpdateSource.values().length);
		return oldest == null ? null : oldest.atOffset(ZoneOffset.UTC).withOffsetSameInstant(KOREA_OFFSET);
	}

	private LocalDate today() {
		return clock.instant().atZone(UpdateWindow.KOREA).toLocalDate();
	}
}
