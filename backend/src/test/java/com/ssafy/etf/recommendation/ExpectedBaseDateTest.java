package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 기대 기준일과 거래일 수 (data-pipeline.md '데이터 유효기간', Issue #175). 휴장일 달력이 아직 없어 월~금을 거래일로 본다.
 */
class ExpectedBaseDateTest {

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({
		// 2026-12-11은 금요일. 13:00(KST) 전이면 D는 목요일, 기대 기준일은 수요일
		"2026-12-11T03:59:59Z, 2026-12-09",
		// 13:00부터 D는 금요일, 기대 기준일은 목요일
		"2026-12-11T04:00:00Z, 2026-12-10",
		// 토·일·월요일 13:00 전에는 목요일을 유지한다
		"2026-12-12T10:00:00Z, 2026-12-10",
		"2026-12-14T03:00:00Z, 2026-12-10",
		// 월요일 13:00부터 금요일
		"2026-12-14T04:00:00Z, 2026-12-11",
		// UTC로는 전날이어도 한국 날짜로 판단한다(2026-12-15 화 08:00 KST)
		"2026-12-14T23:00:00Z, 2026-12-11"})
	@DisplayName("한국 시각으로 가장 최근에 13:00이 지난 거래일의 직전 거래일이다")
	void expectedBaseDateIsTradingDayBeforeLastOnePmPassed(String now, String expected) {
		assertThat(ExpectedBaseDate.at(Instant.parse(now))).isEqualTo(LocalDate.parse(expected));
	}

	@ParameterizedTest(name = "{0} ~ {1} = {2}")
	@CsvSource({
		"2026-12-10, 2026-12-10, 0",
		"2026-12-09, 2026-12-10, 1",
		// 금 → 다음 주 목: 토·일을 세지 않는다
		"2026-12-04, 2026-12-10, 4",
		"2026-12-03, 2026-12-10, 5",
		// 더 최신이면 0이다
		"2026-12-11, 2026-12-10, 0"})
	@DisplayName("두 날짜 사이의 거래일 수는 주말을 세지 않는다")
	void countsTradingDaysBetween(String older, String expected, long days) {
		assertThat(ExpectedBaseDate.tradingDaysBetween(LocalDate.parse(older), LocalDate.parse(expected)))
			.isEqualTo(days);
	}

	@Test
	@DisplayName("주말 날짜에서 세어도 거래일만 센다")
	void countsFromWeekend() {
		// 토요일 → 다음 주 금요일: 월~금 5일
		assertThat(ExpectedBaseDate.tradingDaysBetween(LocalDate.parse("2026-12-05"), LocalDate.parse("2026-12-11")))
			.isEqualTo(5);
	}
}
