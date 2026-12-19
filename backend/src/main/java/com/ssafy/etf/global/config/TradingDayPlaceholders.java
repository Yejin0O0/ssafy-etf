package com.ssafy.etf.global.config;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.etf.datacollect.TradingCalendar;

/**
 * Flyway에 넘기는 날짜 placeholder (Issue #241). 서버를 켠 때의 기대 기준일과 그 전 거래일들이다. 수집 배치·AI 추천 카드와 같은 달력으로 센다.
 * 달력 날짜로 세는 더미 데이터(ETF 소식의 최근 7일, Issue #349)를 위해 서버를 켠 한국 날짜도 함께 넘긴다.
 *
 * @param today 서버를 켠 한국 날짜
 * @param tradingDays 기대 기준일부터 거슬러 올라간 거래일. 0번이 기대 기준일이다
 */
record TradingDayPlaceholders(LocalDate today, List<LocalDate> tradingDays) {

	/** 기대 기준일 앞으로 몇 거래일까지 둘지 */
	static final int TRADING_DAYS_BEFORE = 5;

	/** placeholder 이름 앞부분. 뒤에 기대 기준일에서 거슬러 올라간 거래일 수가 붙는다 */
	static final String PLACEHOLDER_PREFIX = "trading_day_";

	/** 서버를 켠 한국 날짜의 placeholder 이름 */
	static final String TODAY_PLACEHOLDER = "korea_today";

	TradingDayPlaceholders {
		tradingDays = List.copyOf(tradingDays);
	}

	static TradingDayPlaceholders at(TradingCalendar calendar, Instant now) {
		List<LocalDate> days = new ArrayList<>();
		days.add(calendar.expectedBaseDate(now));
		for (int i = 0; i < TRADING_DAYS_BEFORE; i++) {
			days.add(calendar.previousTradingDay(days.getLast()));
		}
		return new TradingDayPlaceholders(now.atZone(TradingCalendar.KOREA).toLocalDate(), days);
	}

	LocalDate expectedBaseDate() {
		return tradingDays.getFirst();
	}

	/** {@code trading_day_0}(기대 기준일)부터 {@code trading_day_5}까지와 {@code korea_today}. 값은 yyyy-MM-dd다 */
	Map<String, String> placeholders() {
		Map<String, String> placeholders = new LinkedHashMap<>();
		placeholders.put(TODAY_PLACEHOLDER, today.toString());
		for (int i = 0; i < tradingDays.size(); i++) {
			placeholders.put(PLACEHOLDER_PREFIX + i, tradingDays.get(i).toString());
		}
		return placeholders;
	}
}
