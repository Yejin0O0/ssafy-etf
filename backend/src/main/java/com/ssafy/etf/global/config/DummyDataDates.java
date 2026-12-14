package com.ssafy.etf.global.config;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.etf.datacollect.TradingCalendar;

/**
 * dummy 프로필 더미 데이터(dummy-data/R__etf.sql)의 날짜 (Issue #241). 서버를 켠 때의 기대 기준일을 공개 기준일로 두고, 그 전 거래일을 함께 둔다.
 * <p>
 * 더미 날짜를 고정하면 날이 지날수록 카드 안전 필터의 5거래일 만료(ADR 0028)에 걸려 AI 추천 카드가 사라진다. 수집 배치·카드와 같은 달력으로 센다.
 *
 * @param tradingDays 공개 기준일부터 거슬러 올라간 거래일. 0번이 공개 기준일이다
 */
record DummyDataDates(List<LocalDate> tradingDays) {

	/** 공개 기준일 앞으로 몇 거래일까지 둘지. 상장폐지 더미(D00033)가 5거래일 전 시세에서 멈춘다 */
	static final int TRADING_DAYS_BEFORE = 5;

	/** Flyway placeholder 이름 앞부분. 뒤에 공개 기준일에서 거슬러 올라간 거래일 수가 붙는다 */
	static final String PLACEHOLDER_PREFIX = "dummy_trading_day_";

	DummyDataDates {
		tradingDays = List.copyOf(tradingDays);
	}

	static DummyDataDates at(TradingCalendar calendar, Instant now) {
		List<LocalDate> days = new ArrayList<>();
		days.add(calendar.expectedBaseDate(now));
		for (int i = 0; i < TRADING_DAYS_BEFORE; i++) {
			days.add(calendar.previousTradingDay(days.getLast()));
		}
		return new DummyDataDates(days);
	}

	LocalDate publishedBaseDate() {
		return tradingDays.getFirst();
	}

	/** {@code dummy_trading_day_0}(공개 기준일)부터 {@code dummy_trading_day_5}까지. 값은 yyyy-MM-dd다 */
	Map<String, String> placeholders() {
		Map<String, String> placeholders = new LinkedHashMap<>();
		for (int i = 0; i < tradingDays.size(); i++) {
			placeholders.put(PLACEHOLDER_PREFIX + i, tradingDays.get(i).toString());
		}
		return placeholders;
	}
}
