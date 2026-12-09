package com.ssafy.etf.etf;

import static com.ssafy.etf.etf.HomeIndex.*;
import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 오늘의 INDEX 세트 순서 (MVP-H02, ADR 0034, docs/data/home-index.md).
 */
class HomeIndexTest {

	@Test
	@DisplayName("홈 INDEX는 home-index.md 표 순서대로 8개다")
	void hasEightInDocumentOrder() {
		assertThat(HomeIndex.values()).containsExactly(DOMESTIC_MARKET, US_MARKET, SEMICONDUCTOR, AI_TECH,
			SECONDARY_BATTERY, DOMESTIC_BOND, COVERED_CALL, REITS);
	}

	@Test
	@DisplayName("2026-12-08(Day-of-year 342, 342 mod 8 = 6)은 6번부터 6개를 순환해 고른다")
	void picksSixCyclicallyFromDayOfYearModPoolSize() {
		assertThat(HomeIndex.setOf(LocalDate.parse("2026-12-08")))
			.containsExactly(COVERED_CALL, REITS, DOMESTIC_MARKET, US_MARKET, SEMICONDUCTOR, AI_TECH);
	}

	@Test
	@DisplayName("Day-of-year가 8의 배수면 0번부터 고른다")
	void startsAtZero() {
		// 2026-01-08은 Day-of-year 8
		assertThat(HomeIndex.setOf(LocalDate.parse("2026-01-08")))
			.containsExactly(DOMESTIC_MARKET, US_MARKET, SEMICONDUCTOR, AI_TECH, SECONDARY_BATTERY, DOMESTIC_BOND);
	}

	@Test
	@DisplayName("같은 날짜면 언제 불러도 같은 세트다")
	void sameDateSameSet() {
		LocalDate date = LocalDate.parse("2026-07-15");

		assertThat(HomeIndex.setOf(date)).isEqualTo(HomeIndex.setOf(date));
	}
}
