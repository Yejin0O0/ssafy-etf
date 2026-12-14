package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * 상장폐지 감지 (Issue #224, data-pipeline.md 신규 상장·상장폐지). {@code KRX_DAILY}가 성공한 거래일의 목록과 준비 테이블을 비교한다.
 * 출처가 상장 상태를 직접 주지 않아서 이렇게 판정한다.
 * <ul>
 *   <li>처음 빠진 상장 종목은 {@code missing_since}에 그 거래일을 남긴다(유예). 상장 상태 그대로다.</li>
 *   <li>유예 중인 종목이 다음 성공일에도 빠지면 {@code DELISTED}로 바꾸고 처음 빠진 거래일을 감지일로 남긴다.</li>
 *   <li>목록에 다시 나타나면 유예를 지우고, 상장폐지였으면 상장으로 되돌리고 감지일·폐지일을 지운다.</li>
 * </ul>
 * 다음 날은 감지하지 않는다(세지도 초기화하지도 않는다, PR #227 리뷰).
 * <ul>
 *   <li>직전 거래일 비교 건수가 없어 90% 검사를 하지 못한 날: 목록이 충분한지 확인하지 못했다.</li>
 *   <li>더 늦은 기준일의 {@code KRX_DAILY}를 이미 실행한 날(성공 여부 무관): 지난 목록으로 최신 판정을 되돌리지 않는다. 그 늦은 날의 재실행이
 *   실패해 {@code SUCCESS}가 빠져도 그날 커밋한 감지 결과는 남아 있기 때문이다. 같은 기준일 재실행은 감지한다.</li>
 * </ul>
 * {@code KRX_DAILY} 기준일 트랜잭션 안에서만 부른다({@link KrxDailyPriceWriter#saveDaily}). 결과는 준비 테이블에만 쓰고 공개는
 * etf-data/08이 한다(ADR 0030). 기본 데이터는 지우지 않는다.
 */
@Service
public class DelistingDetector {

	private final DelistingDetectionMapper mapper;
	private final Clock clock;

	public DelistingDetector(DelistingDetectionMapper mapper, Clock clock) {
		this.mapper = mapper;
		this.clock = clock;
	}

	/**
	 * @param presentTickers 그날 목록에 있는 종목코드. 검증에서 제외했지만 종목코드를 아는 종목(④)을 포함한다
	 * @param countChecked 그날 목록이 90% 검사를 거쳤다
	 */
	public Detected detect(LocalDate baseDate, Set<String> presentTickers, boolean countChecked) {
		if (!countChecked) {
			return Detected.skipped(SkipReason.COUNT_UNCHECKED);
		}
		LocalDate latest = mapper.findLatestDailyBaseDate();
		if (latest != null && latest.isAfter(baseDate)) {
			return Detected.skipped(SkipReason.LATER_BASE_DATE_RUN);
		}
		List<String> graceStarted = new ArrayList<>();
		List<String> graceCleared = new ArrayList<>();
		List<String> delisted = new ArrayList<>();
		List<String> relisted = new ArrayList<>();
		for (EtfListingState state : mapper.findStagingListingStates()) {
			boolean present = presentTickers.contains(state.ticker());
			boolean listed = state.listingStatus() == ListingStatus.LISTED;
			if (present && !listed) {
				relisted.add(state.ticker());
			} else if (present && state.missingSince() != null) {
				graceCleared.add(state.ticker());
			} else if (!present && listed && state.missingSince() == null) {
				graceStarted.add(state.ticker());
			} else if (!present && listed && state.missingSince().isBefore(baseDate)) {
				delisted.add(state.ticker());
			}
		}
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		if (!graceStarted.isEmpty()) {
			mapper.startGrace(graceStarted, baseDate, now);
		}
		if (!graceCleared.isEmpty()) {
			mapper.clearGrace(graceCleared, now);
		}
		if (!delisted.isEmpty()) {
			mapper.markDelisted(delisted, now);
		}
		if (!relisted.isEmpty()) {
			mapper.relist(relisted, now);
		}
		return new Detected(graceStarted.size(), graceCleared.size(), delisted.size(), relisted.size(), null);
	}

	/**
	 * 바꾼 종목 수. 로그에는 종목코드 없이 이 수만 남긴다.
	 *
	 * @param skipReason 감지하지 않았으면 그 이유, 감지했으면 {@code null}
	 */
	public record Detected(int graceStartedCount, int graceClearedCount, int delistedCount, int relistedCount,
		SkipReason skipReason) {

		static Detected skipped(SkipReason reason) {
			return new Detected(0, 0, 0, 0, reason);
		}
	}

	/** 감지하지 않은 이유 */
	public enum SkipReason {
		/** 직전 거래일 비교 건수가 없어 90% 검사를 하지 못했다 */
		COUNT_UNCHECKED,
		/** 더 늦은 기준일의 KRX_DAILY를 이미 실행했다 */
		LATER_BASE_DATE_RUN
	}
}
