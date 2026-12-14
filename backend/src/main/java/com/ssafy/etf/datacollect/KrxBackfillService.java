package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * KRX 누락분 채우기 (data-pipeline.md 누락분 채우기·일상 수집 1단계, Issue #215). 목표 거래일 T를 뺀 직전 20거래일 안에서 KRX 시세가 성공하지
 * 않은 날짜를 오래된 순서로 기준일마다 {@code KRX_BACKFILL}로 받는다. ④ 검증 실패로 끝난 {@code KRX_BACKFILL} 날짜는 다시 받아도 결과가 같아
 * 자동으로 다시 부르지 않는다(재시도 표 ④). T는 {@code KRX_DAILY}가 맡는다. 그보다 오래된 빈 날짜는 초기 적재가
 * 처리한다. 공통 실행 잠금 안에서 부른다.
 */
@Service
public class KrxBackfillService {

	static final int WINDOW_TRADING_DAYS = 20;

	private final KrxDailyPriceService priceService;
	private final KrxDailyPriceMapper mapper;
	private final TradingCalendarService calendarService;

	public KrxBackfillService(KrxDailyPriceService priceService, KrxDailyPriceMapper mapper,
		TradingCalendarService calendarService) {
		this.priceService = priceService;
		this.mapper = mapper;
		this.calendarService = calendarService;
	}

	/**
	 * @param target 목표 거래일 T
	 * @return 채우려고 시도한 기준일(오래된 순서). 각 결과는 그 기준일의 {@code KRX_BACKFILL} 이력에 있다
	 */
	public List<LocalDate> fillMissing(BatchRunContext context, LocalDate target) {
		return fill(context, window(target));
	}

	/**
	 * 주어진 거래일 가운데 KRX 시세가 성공하지 않았고 ④ 검증 실패로 끝나지도 않은 날을 기준일마다 {@code KRX_BACKFILL}로 받는다. 누락분 채우기와
	 * 초기 적재가 기간만 바꿔 같이 쓴다(data-pipeline.md 초기 적재).
	 *
	 * @param dates 오래된 순서의 거래일
	 * @return 받으려고 시도한 기준일(오래된 순서)
	 */
	public List<LocalDate> fill(BatchRunContext context, List<LocalDate> dates) {
		if (dates.isEmpty()) {
			return List.of();
		}
		Set<LocalDate> skipped = new HashSet<>(mapper.findSuccessDates(dates.getFirst(), dates.getLast()));
		skipped.addAll(mapper.findValidationFailedBackfillDates(dates.getFirst(), dates.getLast()));
		List<LocalDate> missing = dates.stream().filter(date -> !skipped.contains(date)).toList();
		missing.forEach(date -> priceService.collect(context, date, BatchJob.KRX_BACKFILL));
		return missing;
	}

	/** T를 뺀 직전 20거래일(오래된 순서) */
	List<LocalDate> window(LocalDate target) {
		TradingCalendar calendar = calendarService.calendar();
		List<LocalDate> dates = new ArrayList<>();
		LocalDate date = target;
		for (int i = 0; i < WINDOW_TRADING_DAYS; i++) {
			date = calendar.previousTradingDay(date);
			dates.add(date);
		}
		Collections.reverse(dates);
		return dates;
	}
}
