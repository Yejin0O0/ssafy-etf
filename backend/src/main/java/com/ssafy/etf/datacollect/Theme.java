package com.ssafy.etf.datacollect;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 테마 키워드 사전 ({@code docs/data/classification.md}의 '테마 키워드 사전'). 상품명·기초지수명에 포함어가 하나라도 있으면 그 테마를 붙인다.
 * 제외어는 없다. 테마 이름은 관심 분야 선택지와 글자까지 같아야 한다.
 */
public enum Theme {

	SEMICONDUCTOR("반도체", List.of("반도체", "메모리", "비메모리", "DRAM", "낸드", "CPU", "필라델피아")),
	AI_TECH("AI·기술", List.of("AI", "인공지능", "빅테크", "생성형")),
	SECONDARY_BATTERY("2차전지", List.of("2차전지", "배터리", "전고체", "리튬"));

	private final String label;
	private final List<String> keywords;

	Theme(String label, List<String> keywords) {
		this.label = label;
		this.keywords = keywords;
	}

	public String getLabel() {
		return label;
	}

	public List<String> getKeywords() {
		return keywords;
	}

	/** 사전의 테마 이름. {@code themes}에 저장하는 값이다 */
	public static List<String> labels() {
		return Arrays.stream(values()).map(Theme::getLabel).toList();
	}

	/**
	 * 텍스트들에 포함어가 걸리는 테마 이름을 사전 순서대로 돌려준다. 걸리지 않으면 빈 배열이다. 영문은 대소문자를 구분하지 않는다.
	 */
	static List<String> match(List<String> texts) {
		List<String> lowered = texts.stream().map(text -> text.toLowerCase(Locale.ROOT)).toList();
		return Arrays.stream(values())
			.filter(theme -> theme.keywords.stream()
				.map(keyword -> keyword.toLowerCase(Locale.ROOT))
				.anyMatch(keyword -> lowered.stream().anyMatch(text -> text.contains(keyword))))
			.map(Theme::getLabel)
			.toList();
	}
}
