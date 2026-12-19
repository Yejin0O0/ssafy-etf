package com.ssafy.etf.updates;

import java.util.stream.Collectors;

/**
 * 원문 발췌를 해설 LLM 입력으로 바꾼다 (UPD-06 보충, updates-content.md 5절). 발췌의 표는 행마다 한 줄, 칸은 {@code " | "}로 이어져 있다
 * ({@link SourceTextFormatter}). 표의 행은 첫 칸을 항목으로 둔 '항목: 값' 줄로 바꾸고 나머지 칸은 {@code " | "}로 잇는다. 빈 셀
 * {@code -}는 그대로 남겨 칸이 밀려 읽히지 않게 한다. 글자는 고치지 않아 근거 대조(공백·표 구분자를 뺀 부분 문자열)가 원문 발췌와 맞는다.
 */
public final class SourceTablePreprocessor {

	static final String CELL = " | ";

	private SourceTablePreprocessor() {
		// 인스턴스를 만들지 않는다
	}

	public static String toLlmInput(String excerpt) {
		return excerpt.lines().map(SourceTablePreprocessor::convertLine).collect(Collectors.joining("\n"));
	}

	private static String convertLine(String line) {
		int first = line.indexOf(CELL);
		if (first < 0) {
			return line;
		}
		return line.substring(0, first) + ": " + line.substring(first + CELL.length());
	}
}
