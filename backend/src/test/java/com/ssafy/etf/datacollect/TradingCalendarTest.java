package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.TimeZone;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 거래일 판정, 목표 거래일, 기대 기준일 (data-pipeline.md '휴장일'·'실행 방식과 일상 수집'·'데이터 유효기간', Issue #210·#212).
 * <p>
 * 휴장일은 가짜다. 2026-12-16(수)·17(목)·18(금)과 22(화)가 거래일이고 21(월)을 휴장일로 둔다.
 */
class TradingCalendarTest {

	private static final LocalDate FAKE_HOLIDAY_MONDAY = LocalDate.parse("2026-12-21");
	private static final TradingCalendar CALENDAR = new TradingCalendar(List.of(FAKE_HOLIDAY_MONDAY));

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({
		"2026-12-18, true",
		"2026-12-19, false",
		"2026-12-20, false",
		"2026-12-21, false",
		"2026-12-22, true"})
	@DisplayName("토·일요일과 market_holiday의 날짜는 거래일이 아니다")
	void weekendsAndMarketHolidaysAreNotTradingDays(String date, boolean expected) {
		assertThat(CALENDAR.isTradingDay(LocalDate.parse(date))).isEqualTo(expected);
	}

	@Test
	@DisplayName("월요일이 휴장일일 때 화요일에 실행하면 목표 거래일은 직전 금요일이다")
	void targetTradingDaySkipsWeekendAndMondayHoliday() {
		// 화요일 10:00 (한국 시각)
		Instant tuesday = Instant.parse("2026-12-22T01:00:00Z");

		assertThat(CALENDAR.targetTradingDay(tuesday)).isEqualTo(LocalDate.parse("2026-12-18"));
	}

	@ParameterizedTest(name = "{0}: 기대 기준일 {2}, 목표 거래일 {3}")
	@CsvSource({
		// 시각(한국), UTC 시각, 기대 기준일, 목표 거래일
		"금 08:30, 2026-12-17T23:30:00Z, 2026-12-16, 2026-12-17",
		"금 13:00, 2026-12-18T04:00:00Z, 2026-12-17, 2026-12-17",
		"토 12:00, 2026-12-19T03:00:00Z, 2026-12-17, 2026-12-18",
		"일 12:00, 2026-12-20T03:00:00Z, 2026-12-17, 2026-12-18",
		"월 14:00, 2026-12-21T05:00:00Z, 2026-12-17, 2026-12-18",
		"화 08:30, 2026-12-21T23:30:00Z, 2026-12-17, 2026-12-18",
		"화 13:00, 2026-12-22T04:00:00Z, 2026-12-18, 2026-12-18"})
	@DisplayName("월요일 휴장 주의 시각별 기대 기준일과 목표 거래일은 배치 설계의 표와 같다")
	void expectedBaseDateAndTargetTradingDayByTime(String koreaTime, String now, String expectedBaseDate,
		String targetTradingDay) {
		Instant instant = Instant.parse(now);

		assertThat(CALENDAR.expectedBaseDate(instant)).isEqualTo(LocalDate.parse(expectedBaseDate));
		assertThat(CALENDAR.targetTradingDay(instant)).isEqualTo(LocalDate.parse(targetTradingDay));
	}

	@Test
	@DisplayName("서버 시간대가 UTC여도 한국 날짜와 시각으로 계산한다")
	void sameResultWhenServerZoneIsUtc() {
		TimeZone original = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
			// UTC로는 월요일 23:30이지만 한국은 화요일 08:30이다
			Instant tuesdayMorningInKorea = Instant.parse("2026-12-21T23:30:00Z");

			assertThat(CALENDAR.expectedBaseDate(tuesdayMorningInKorea)).isEqualTo(LocalDate.parse("2026-12-17"));
			assertThat(CALENDAR.targetTradingDay(tuesdayMorningInKorea)).isEqualTo(LocalDate.parse("2026-12-18"));
		} finally {
			TimeZone.setDefault(original);
		}
	}

	@ParameterizedTest(name = "{0} ~ {1}: 5거래일 이상 {2}")
	@CsvSource({
		// 휴장일이 없는 주: 5거래일 차이
		"2026-12-03, 2026-12-10, true",
		"2026-12-04, 2026-12-10, false",
		// 아주 오래된 날짜도 기준만큼만 세고 판정한다
		"2016-01-04, 2026-12-10, true",
		"2026-12-11, 2026-12-10, false",
		// 토요일 → 다음 주 금요일: 5거래일
		"2026-12-05, 2026-12-11, true",
		// 12-16(수) ~ 12-23(수)은 달력상 5평일이지만 21일(월)이 휴장이라 4거래일이다
		"2026-12-16, 2026-12-23, false",
		"2026-12-16, 2026-12-24, true"})
	@DisplayName("N거래일 이상 오래됐는지는 주말과 휴장일을 빼고 센다")
	void tradingDaysOlderSkipsHolidays(String older, String newer, boolean expected) {
		assertThat(CALENDAR.isAtLeastTradingDaysOlder(LocalDate.parse(older), LocalDate.parse(newer), 5))
			.isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({"2026-12-21, 2026-12-21, true", "2026-12-01, 2026-12-31, true", "2026-12-22, 2026-12-31, false",
		"2026-12-01, 2026-12-20, false"})
	@DisplayName("범위 양 끝을 넣어 휴장일이 있는지 본다 (초기 적재의 휴장일 확인)")
	void hasHolidayBetweenIncludesBothEnds(String from, String to, boolean expected) {
		assertThat(CALENDAR.hasHolidayBetween(LocalDate.parse(from), LocalDate.parse(to))).isEqualTo(expected);
	}
}
