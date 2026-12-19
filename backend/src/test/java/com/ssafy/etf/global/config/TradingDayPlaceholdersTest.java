package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.TradingCalendar;

/**
 * Flyway 거래일 placeholder는 서버를 켠 때의 기대 기준일에서 센다 (Issue #241).
 */
class TradingDayPlaceholdersTest {

	private static final TradingCalendar NO_HOLIDAY = new TradingCalendar(List.of());

	@Test
	@DisplayName("2026-12-15 13:00 뒤에 켜면 기대 기준일(12-14)과 직전 거래일 다섯 개를 준다")
	void usesExpectedBaseDateAsPublishedBaseDate() {
		TradingDayPlaceholders dates = TradingDayPlaceholders.at(NO_HOLIDAY, korea("2026-12-15T14:00"));

		assertThat(dates.tradingDays()).containsExactly(date("2026-12-14"), date("2026-12-11"), date("2026-12-10"),
			date("2026-12-09"), date("2026-12-08"), date("2026-12-07"));
		assertThat(dates.expectedBaseDate()).isEqualTo(date("2026-12-14"));
	}

	@Test
	@DisplayName("거래일 13:00 전에 켜면 전에 정해진 기대 기준일을 쓴다")
	void keepsPreviousExpectedBaseDateBeforeUpdateTime() {
		assertThat(TradingDayPlaceholders.at(NO_HOLIDAY, korea("2026-12-15T10:00")).expectedBaseDate())
			.isEqualTo(date("2026-12-11"));
	}

	@Test
	@DisplayName("휴장일은 건너뛰고 거래일로 센다")
	void skipsMarketHolidays() {
		// 가짜 휴장일
		TradingCalendar calendar = new TradingCalendar(List.of(date("2027-03-08")));

		assertThat(TradingDayPlaceholders.at(calendar, korea("2027-03-10T14:00")).tradingDays()).containsExactly(
			date("2027-03-09"), date("2027-03-05"), date("2027-03-04"), date("2027-03-03"), date("2027-03-02"),
			date("2027-03-01"));
	}

	@Test
	@DisplayName("Flyway placeholder 이름은 trading_day_<거래일 전 수>와 korea_today(서버를 켠 한국 날짜)이고 값은 yyyy-MM-dd다")
	void exposesTradingDaysAsPlaceholders() {
		TradingDayPlaceholders dates = TradingDayPlaceholders.at(NO_HOLIDAY, korea("2026-12-15T14:00"));

		assertThat(dates.placeholders()).containsExactlyInAnyOrderEntriesOf(Map.of(
			"korea_today", "2026-12-15",
			"trading_day_0", "2026-12-14",
			"trading_day_1", "2026-12-11",
			"trading_day_2", "2026-12-10",
			"trading_day_3", "2026-12-09",
			"trading_day_4", "2026-12-08",
			"trading_day_5", "2026-12-07"));
	}

	private static Instant korea(String localDateTime) {
		return LocalDateTime.parse(localDateTime).atZone(TradingCalendar.KOREA).toInstant();
	}

	private static LocalDate date(String value) {
		return LocalDate.parse(value);
	}
}
