package com.ssafy.etf.datacollect;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code market_holiday}로 거래일 달력을 만든다 (data-pipeline.md '휴장일'). 수집 배치와 AI 추천 카드가 같은 달력을 쓴다.
 */
@Service
public class TradingCalendarService {

	private final MarketHolidayMapper mapper;

	public TradingCalendarService(MarketHolidayMapper mapper) {
		this.mapper = mapper;
	}

	/** 지금 {@code market_holiday}로 만든 달력. 휴장일은 수십 행이라 부를 때마다 읽는다 */
	@Transactional(readOnly = true)
	public TradingCalendar calendar() {
		return new TradingCalendar(mapper.findAllDates());
	}

	/** 휴장일 시드를 넣는다. 한 번에 넣고, 하나라도 실패하면 모두 넣지 않는다 */
	@Transactional
	public void saveHolidays(List<MarketHoliday> holidays) {
		holidays.forEach(mapper::upsert);
	}
}
