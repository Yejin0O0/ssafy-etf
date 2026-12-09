package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 홈 캐러셀 한 장이 소개하는 분류 축 (MVP-H02, ADR 0033). 순서와 선정 조건은 {@code docs/data/home-index.md} 표와 같고,
 * 조건 SQL은 {@code mapper/HomeEtfIndexMapper.xml}에 있다. 테마 축은 {@code themes} 사전과 글자까지 같은 테마 이름을 갖는다.
 */
public enum HomeIndex {

	DOMESTIC_MARKET(null),
	US_MARKET(null),
	SEMICONDUCTOR("반도체"),
	AI_TECH("AI·기술"),
	SECONDARY_BATTERY("2차전지"),
	DOMESTIC_BOND(null),
	COVERED_CALL(null),
	REITS(null);

	/** 하루 세트의 카드 수 */
	public static final int SET_SIZE = 6;

	private final String theme;

	HomeIndex(String theme) {
		this.theme = theme;
	}

	/** 테마로 고르는 축이면 {@code themes}에 들어 있어야 하는 테마 이름, 아니면 null */
	public String getTheme() {
		return theme;
	}

	/**
	 * 그날의 세트. 시작 인덱스 {@code Day-of-year mod 풀 크기}부터 {@link #SET_SIZE}개를 순환해 고른다(ADR 0034).
	 *
	 * @param date KST 날짜
	 */
	public static List<HomeIndex> setOf(LocalDate date) {
		HomeIndex[] pool = values();
		int start = date.getDayOfYear() % pool.length;
		List<HomeIndex> set = new ArrayList<>(SET_SIZE);
		for (int offset = 0; offset < SET_SIZE; offset++) {
			set.add(pool[(start + offset) % pool.length]);
		}
		return List.copyOf(set);
	}
}
