package com.ssafy.etf.global.text;

import java.util.regex.Pattern;

/**
 * Unicode {@code White_Space} 문자 처리. 입력값 앞뒤 공백 제거는 이 함수 하나로 한다(MVP-S01 보충, MVP-C03·C04·C07·C08).
 * Java {@link String#strip()}과 FE {@code trim()}은 지우는 문자 집합이 서로 달라 쓰지 않는다.
 */
public final class UnicodeWhiteSpace {

	private static final Pattern EDGES = Pattern.compile("^\\p{IsWhite_Space}+|\\p{IsWhite_Space}+$");
	private static final Pattern ANY = Pattern.compile("\\p{IsWhite_Space}+");

	private UnicodeWhiteSpace() {
		// 정적 함수만 둔다
	}

	/** 양 끝의 {@code White_Space} 문자를 지운다. 가운데 공백은 둔다. */
	public static String strip(String value) {
		return EDGES.matcher(value).replaceAll("");
	}

	/** 모든 {@code White_Space} 문자를 지운다. */
	public static String removeAll(String value) {
		return ANY.matcher(value).replaceAll("");
	}
}
