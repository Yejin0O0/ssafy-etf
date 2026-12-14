package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 휴장일 CSV 읽기 (Issue #210). 날짜는 가짜다.
 */
class MarketHolidaySeedTest {

	@Test
	@DisplayName("머리글·빈 줄·주석을 건너뛰고 날짜와 이름을 읽는다. 이름은 비어 있어도 된다")
	void parsesDateAndName() {
		List<String> lines = List.of("﻿holiday_date,name", "", "# 가짜 휴장일", "2026-12-21,가짜 휴장일",
			" 2026-12-23 , ", "2026-12-24");

		assertThat(MarketHolidaySeed.parse(lines)).containsExactly(
			new MarketHoliday(LocalDate.parse("2026-12-21"), "가짜 휴장일"),
			new MarketHoliday(LocalDate.parse("2026-12-23"), null),
			new MarketHoliday(LocalDate.parse("2026-12-24"), null));
	}

	@Test
	@DisplayName("날짜 형식이 틀리면 몇 번째 줄인지 알리고 아무것도 넣지 않는다")
	void rejectsInvalidDateWithLineNumber() {
		List<String> lines = List.of("holiday_date,name", "2026-12-21,가짜", "2026/12/22,가짜");

		assertThatThrownBy(() -> MarketHolidaySeed.parse(lines)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("3번째 줄");
	}

	@Test
	@DisplayName("이름이 market_holiday.name 길이(100자)를 넘으면 몇 번째 줄인지 알린다")
	void rejectsTooLongNameWithLineNumber() {
		List<String> lines = List.of("2026-12-21," + "가".repeat(101));

		assertThatThrownBy(() -> MarketHolidaySeed.parse(lines)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("1번째 줄");
	}

	@Test
	@DisplayName("첫 줄의 머리글만 건너뛴다. 머리글처럼 시작하는 다른 줄은 틀린 줄로 알린다")
	void skipsOnlyExactHeaderOnFirstLine() {
		List<String> lines = List.of("holiday_date,name", "holiday_date=2026-12-21,가짜");

		assertThatThrownBy(() -> MarketHolidaySeed.parse(lines)).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("2번째 줄");
	}
}
