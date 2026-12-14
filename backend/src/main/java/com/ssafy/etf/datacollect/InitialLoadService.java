package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 시세 이력 초기 적재 (data-pipeline.md 초기 적재, Issue #225). 위험 수준 계산에 필요한 T₀ − 1,106일부터 T₀까지의 거래일 KRX 시세를
 * 누락분 채우기와 같은 적재 로직({@link KrxBackfillService#fill})으로 기준일마다 {@code KRX_BACKFILL}로 받는다.
 * <ul>
 *   <li>전체 진행은 {@code INITIAL_LOAD} 한 행에 남긴다. {@code base_date}는 적재 시작일이다.</li>
 *   <li>이미 성공한 기준일과 ④ 검증 실패로 끝난 {@code KRX_BACKFILL} 기준일은 부르지 않는다. 그래서 멈춘 뒤 다시 돌리면 남은 날만 받는다.</li>
 *   <li>④가 아닌 실패 기준일이 남으면 {@code FAILED}다. ④ 기준일만 남으면 다시 받아도 결과가 같으므로 {@code SUCCESS}로 두고 일수를 메시지에
 *       남긴다.</li>
 *   <li>같은 적재 시작일의 {@code INITIAL_LOAD}가 이미 {@code SUCCESS}이고 지금 범위로 다시 세어도 그대로면 그 행을 다시 열지 않는다. 휴장일을
 *       고쳐 범위가 바뀌었으면 다시 실행한다.</li>
 *   <li>적재 범위에 휴장일이 하나도 없으면 휴장일 CSV를 넣지 않은 것으로 보고 KRX를 부르지 않는다. 휴장일마다 0건 호출이 생기기 때문이다.</li>
 * </ul>
 * 공통 실행 잠금 안에서 부른다.
 */
@Service
public class InitialLoadService {

	private static final Logger log = LoggerFactory.getLogger(InitialLoadService.class);

	/** 156주 + 14일. 156번째 주간 종가(T₀ − 1,092일 이하의 마지막 거래일)가 긴 연휴에 걸려도 빠지지 않게 2주를 더 둔다 */
	static final int RANGE_DAYS = 1_106;

	static final String NO_HOLIDAY = "적재 범위에 휴장일이 없다: 휴장일 CSV를 넣은 뒤 다시 실행한다";

	private final KrxBackfillService backfillService;
	private final KrxDailyPriceMapper mapper;
	private final BatchRunLogMapper runLogMapper;
	private final TradingCalendarService calendarService;

	public InitialLoadService(KrxBackfillService backfillService, KrxDailyPriceMapper mapper,
		BatchRunLogMapper runLogMapper, TradingCalendarService calendarService) {
		this.backfillService = backfillService;
		this.mapper = mapper;
		this.runLogMapper = runLogMapper;
		this.calendarService = calendarService;
	}

	/** 적재 시작일. {@code INITIAL_LOAD} 행의 {@code base_date}다 */
	public static LocalDate startDate(LocalDate t0) {
		return t0.minusDays(RANGE_DAYS);
	}

	/**
	 * @param t0 첫 계산 기준일. 실행일의 직전 거래일이다
	 * @return {@code INITIAL_LOAD} 이력에 남긴 상태
	 */
	public BatchStatus load(BatchRunContext context, LocalDate t0) {
		LocalDate start = startDate(t0);
		TradingCalendar calendar = calendarService.calendar();
		boolean hasHoliday = calendar.hasHolidayBetween(start, t0);
		List<LocalDate> days = tradingDays(calendar, t0);
		if (hasHoliday && alreadyLoaded(start, days)) {
			// 성공 행을 다시 열면 RUNNING으로 덮여, 그 사이 중단되면 적재 시작일 표식(risk-level.md 1-1)을 잃는다. 할 일이 없으면 열지 않는다
			log.info("같은 적재 시작일의 초기 적재가 이미 성공했고 범위가 그대로다: start={}, t0={}", start, t0);
			return BatchStatus.SUCCESS;
		}
		BatchAttempt attempt = context.start(BatchJob.INITIAL_LOAD, start);
		if (!hasHoliday) {
			log.warn("초기 적재를 시작하지 않는다: start={}, t0={}, reason={}", start, t0, NO_HOLIDAY);
			context.finish(attempt, BatchResult.failed(null, NO_HOLIDAY));
			return BatchStatus.FAILED;
		}
		List<LocalDate> attempted = backfillService.fill(context, days);
		BatchResult result = summarize(days);
		log.info("초기 적재 끝: start={}, t0={}, tradingDays={}, attempted={}, success={}, fail={}, status={}", start, t0,
			days.size(), attempted.size(), result.successCount(), result.failCount(), result.status());
		context.finish(attempt, result);
		return result.status();
	}

	/**
	 * 같은 적재 시작일의 {@code INITIAL_LOAD}가 이미 {@code SUCCESS}이고, 지금 범위로 다시 세어도 받을 날이 없고 거래일 수·성공·실패 일수가 그대로인지.
	 * 휴장일을 고쳐 범위가 바뀌었으면 다시 실행해 새 거래일을 받고 건수를 고친다.
	 */
	private boolean alreadyLoaded(LocalDate start, List<LocalDate> days) {
		BatchRunLog previous = runLogMapper.find(BatchJob.INITIAL_LOAD, start);
		if (previous == null || previous.status() != BatchStatus.SUCCESS) {
			return false;
		}
		BatchResult current = summarize(days);
		return current.status() == BatchStatus.SUCCESS && current.totalCount().equals(previous.totalCount())
			&& current.successCount().equals(previous.successCount())
			&& current.failCount().equals(previous.failCount());
	}

	/** 적재 시작일부터 T₀까지의 거래일(오래된 순서) */
	List<LocalDate> tradingDays(LocalDate t0) {
		return tradingDays(calendarService.calendar(), t0);
	}

	private static List<LocalDate> tradingDays(TradingCalendar calendar, LocalDate t0) {
		return startDate(t0).datesUntil(t0.plusDays(1)).filter(calendar::isTradingDay).toList();
	}

	private BatchResult summarize(List<LocalDate> days) {
		LocalDate from = days.getFirst();
		LocalDate to = days.getLast();
		Set<LocalDate> succeeded = new HashSet<>(mapper.findSuccessDates(from, to));
		Set<LocalDate> validationFailed = new HashSet<>(mapper.findValidationFailedBackfillDates(from, to));
		int success = 0;
		int validation = 0;
		int other = 0;
		for (LocalDate day : days) {
			if (succeeded.contains(day)) {
				success++;
			} else if (validationFailed.contains(day)) {
				validation++;
			} else {
				other++;
			}
		}
		String validationNote = validation > 0 ? "④ 검증 실패 기준일 " + validation + "일은 다시 받지 않는다" : null;
		if (other == 0) {
			return new BatchResult(BatchStatus.SUCCESS, days.size(), success, validation, null, validationNote);
		}
		String message = "적재하지 못한 기준일 " + other + "일: 기준일별 KRX_BACKFILL 이력을 본다";
		if (validationNote != null) {
			message += ". " + validationNote;
		}
		return new BatchResult(BatchStatus.FAILED, days.size(), success, validation + other, null, message);
	}
}
