package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.support.MutableClock;

/**
 * 받을 구간 (data-pipeline.md 'ETF 소식 수집', Issue #346).
 */
class UpdateWindowTest {

	/** 2026-12-18 07:00 한국 시각. UTC로는 전날이다 */
	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-17T22:00:00Z"));

	@Test
	@DisplayName("오늘은 한국 날짜다. 출처 상태가 없으면 7일 전부터, 있으면 마지막 성공 날짜부터 받고 최근 7일은 오늘과 앞 6일이다")
	void usesKoreanToday() {
		UpdateWindow first = UpdateWindow.of(clock, null);
		UpdateWindow next = UpdateWindow.of(clock,
			new UpdateSourceState(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), LocalDate.of(2026, 12, 17)));

		assertThat(first.today()).isEqualTo(LocalDate.of(2026, 12, 18));
		assertThat(first.from()).isEqualTo(LocalDate.of(2026, 12, 11));
		assertThat(first.to()).isEqualTo(LocalDate.of(2026, 12, 18));
		assertThat(first.recentStart()).isEqualTo(LocalDate.of(2026, 12, 12));
		assertThat(next.from()).isEqualTo(LocalDate.of(2026, 12, 17));
	}
}
