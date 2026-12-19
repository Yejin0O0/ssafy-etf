package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 소식 수집의 날짜 계산 (data-pipeline.md '수집 범위와 이어 받기', UPD-07 보충 '발표일'). 날짜는 모두 한국 날짜다.
 *
 * @param from 받기 시작 날짜. 마지막 성공 날짜, 없으면 7일 전
 * @param to 받는 마지막 날짜. 오늘, 또는 시작에서 14일째
 */
public record UpdateWindow(LocalDate today, LocalDate from, LocalDate to) {

	public static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

	/** 한 번에 받는 최대 날짜 수 */
	static final int MAX_DAYS = 14;
	/** 상태 행이 없을 때 거슬러 시작하는 날 수 */
	static final int FIRST_DAYS_BACK = 7;
	/** '최근 7일'은 오늘과 그 앞 6일이다 */
	static final int RECENT_DAYS = 7;

	public static UpdateWindow of(Clock clock, UpdateSourceState state) {
		LocalDate today = clock.instant().atZone(KOREA).toLocalDate();
		LocalDate from = state == null ? today.minusDays(FIRST_DAYS_BACK) : state.lastSuccessDate();
		if (from.isAfter(today)) {
			from = today;
		}
		LocalDate cap = from.plusDays(MAX_DAYS - 1);
		return new UpdateWindow(today, from, cap.isBefore(today) ? cap : today);
	}

	/** 최근 7일의 첫날 */
	public LocalDate recentStart() {
		return today.minusDays(RECENT_DAYS - 1);
	}

	/** 수집할 때 이미 발표일이 7일을 넘었으면 해설하지 않는다(SKIPPED) */
	public boolean isStale(LocalDate publishedDate) {
		return publishedDate.isBefore(recentStart());
	}
}
