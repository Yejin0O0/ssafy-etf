package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 기대 기준일과 거래일 판정 (data-pipeline.md '데이터 유효기간', Issue #175). 휴장일 달력이 아직 없어 월~금을 거래일로 본다.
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

	@ParameterizedTest(name = "{0} ~ {1}: 5거래일 이상 {2}")
	@CsvSource({
		"2026-12-03, 2026-12-10, true",
		"2026-12-04, 2026-12-10, false",
		// 아주 오래된 날짜도 기준만큼만 세고 판정한다
		"2016-01-04, 2026-12-10, true",
		"2026-12-11, 2026-12-10, false",
		// 토요일 → 다음 주 금요일: 5거래일
		"2026-12-05, 2026-12-11, true"})
	@DisplayName("5거래일 이상 오래됐는지는 거래일 수와 같은 기준으로 판정한다")
	void judgesAtLeastTradingDaysOlder(String older, String newer, boolean expected) {
		assertThat(ExpectedBaseDate.isAtLeastTradingDaysOlder(LocalDate.parse(older), LocalDate.parse(newer), 5))
			.isEqualTo(expected);
	}
}
