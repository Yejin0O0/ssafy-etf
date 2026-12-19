package com.ssafy.etf.updates;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/**
 * 기본 개념 카드 (UPD-02, updates-content.md 1절). 상단 카드로 고를 소식이 없을 때 보인다. 키는 FE·BE가 함께 쓰는 값이고, 선언 순서가 도는
 * 순서다.
 */
public enum UpdateConceptCard {
	DISTRIBUTION,
	TOTAL_FEE,
	INDEX,
	CURRENCY_HEDGE,
	DELISTING_MONEY;

	/** 주 번호를 세기 시작하는 월요일. 이 주가 0번 주다 */
	static final LocalDate FIRST_MONDAY = LocalDate.of(1970, 1, 5);

	/** 한국 날짜가 든 주(월요일 시작)의 카드. 같은 주에는 모든 사용자에게 같은 카드다 */
	public static UpdateConceptCard ofWeek(LocalDate koreaDate) {
		LocalDate monday = koreaDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		long week = ChronoUnit.WEEKS.between(FIRST_MONDAY, monday);
		return values()[(int)Math.floorMod(week, values().length)];
	}
}
