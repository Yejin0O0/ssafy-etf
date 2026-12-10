package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 분배 주기 판단 (MVP-D06, Issue #98).
 */
class DistributionFrequencyTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 10);
	private static final LocalDate LISTED_LONG_AGO = LocalDate.of(2020, 1, 2);

	@ParameterizedTest(name = "최근 12개월 {0}회 → {1}")
	@CsvSource({
		"12, MONTHLY", "10, MONTHLY",
		"5, QUARTERLY", "4, QUARTERLY", "3, QUARTERLY",
		"2, SEMI_ANNUAL",
		"1, ANNUAL",
		"0, NONE",
		"9, UNDETERMINED", "6, UNDETERMINED"})
	@DisplayName("상장 12개월이 지났으면 최근 12개월 지급 횟수로 분배 주기를 정한다")
	void frequencyFromTtmPayCount(int ttmPayCount, DistributionFrequency expected) {
		assertThat(DistributionFrequency.decide(LISTED_LONG_AGO, ttmPayCount, BASE_DATE)).isEqualTo(expected);
	}

	@Test
	@DisplayName("상장 12개월 미만이면 지급 횟수와 관계없이 판단 불가다")
	void listedUnderTwelveMonthsIsUndetermined() {
		assertThat(DistributionFrequency.decide(LocalDate.of(2025, 12, 11), 12, BASE_DATE))
			.isEqualTo(DistributionFrequency.UNDETERMINED);
		assertThat(DistributionFrequency.decide(LocalDate.of(2025, 12, 10), 12, BASE_DATE))
			.isEqualTo(DistributionFrequency.MONTHLY);
	}

	@Test
	@DisplayName("지급 횟수나 상장일이 없으면 정보 미확인(null)이고, 확인된 0회(없음)와 구분된다")
	void missingSourceIsUnknown() {
		assertThat(DistributionFrequency.decide(LISTED_LONG_AGO, null, BASE_DATE)).isNull();
		assertThat(DistributionFrequency.decide(null, 0, BASE_DATE)).isNull();
	}

	@Test
	@DisplayName("분배 주기 값은 월 · 분기 · 반기 · 연 · 없음 · 판단 불가 중 하나다")
	void frequencyLabels() {
		assertThat(DistributionFrequency.values())
			.extracting(DistributionFrequency::getLabel)
			.containsExactly("월", "분기", "반기", "연", "없음", "판단 불가");
	}
}
