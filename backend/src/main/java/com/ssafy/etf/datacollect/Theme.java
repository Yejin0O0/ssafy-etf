package com.ssafy.etf.datacollect;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 테마 키워드 사전 ({@code docs/data/classification.md}의 '테마 키워드 사전'). 상품명·기초지수명에 포함어가 하나라도 있으면 그 테마를 붙인다.
 * 제외어는 없다. 테마 이름은 관심 분야 선택지와 글자까지 같아야 한다.
 */
public enum Theme {

	SEMICONDUCTOR("반도체", List.of("반도체", "메모리", "비메모리", "DRAM", "낸드", "CPU", "필라델피아")),
	AI_TECH("AI·기술", List.of("AI", "인공지능", "빅테크", "생성형")),
	SECONDARY_BATTERY("2차전지", List.of("2차전지", "배터리", "전고체", "리튬"));

	private static final int ASCII_LIMIT = 128;
	private static final String NOT_AFTER_ENGLISH_LETTER = "(?<![A-Za-z])";
	private static final String NOT_BEFORE_ENGLISH_LETTER = "(?![A-Za-z])";

	private final String label;
	private final List<String> keywords;
	private final List<Pattern> patterns;

	Theme(String label, List<String> keywords) {
		this.label = label;
		this.keywords = keywords;
		this.patterns = keywords.stream().map(Theme::toPattern).toList();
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
	 * 텍스트들에 포함어가 걸리는 테마 이름을 사전 순서대로 돌려준다. 걸리지 않으면 빈 배열이다. 영문은 대소문자를 구분하지 않고, 영문 포함어는 앞뒤에
	 * 영문자가 붙어 있으면 단어의 일부로 보고 걸리지 않는다(예: Taiwan의 ai). 'AI전력'처럼 한글·숫자·기호와 붙은 표기는 걸린다.
	 */
	static List<String> match(List<String> texts) {
		return Arrays.stream(values())
			.filter(theme -> theme.patterns.stream()
				.anyMatch(pattern -> texts.stream().anyMatch(text -> pattern.matcher(text).find())))
			.map(Theme::getLabel)
			.toList();
	}

	private static Pattern toPattern(String keyword) {
		String quoted = Pattern.quote(keyword);
		if (keyword.chars().anyMatch(ch -> ch < ASCII_LIMIT && Character.isLetter(ch))) {
			quoted = NOT_AFTER_ENGLISH_LETTER + quoted + NOT_BEFORE_ENGLISH_LETTER;
		}
		return Pattern.compile(quoted, Pattern.CASE_INSENSITIVE);
	}
}
