package com.ssafy.etf.global.text;

import java.util.regex.Pattern;

/**
 * Unicode {@code White_Space} 문자 처리. 입력값 앞뒤 공백 제거는 이 함수 하나로 한다(MVP-S01 보충, MVP-C03·C04·C07·C08).
 * Java {@link String#strip()}과 FE {@code trim()}은 지우는 문자 집합이 서로 달라 쓰지 않는다.
 */
public final class UnicodeWhiteSpace {

	private static final Pattern ANY = Pattern.compile("\\p{IsWhite_Space}+");

	private UnicodeWhiteSpace() {
		// 정적 함수만 둔다
	}

	/** 양 끝의 {@code White_Space} 문자를 지운다. 가운데 공백은 둔다. */
	public static String strip(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && isWhiteSpace(value.charAt(start))) {
			start++;
		}
		while (end > start && isWhiteSpace(value.charAt(end - 1))) {
			end--;
		}
		return value.substring(start, end);
	}

	private static boolean isWhiteSpace(char character) {
		return (character >= 0x0009 && character <= 0x000d) || character == 0x0020 || character == 0x0085
			|| character == 0x00a0
			|| character == 0x1680 || (character >= 0x2000 && character <= 0x200a) || character == 0x2028
			|| character == 0x2029
			|| character == 0x202f || character == 0x205f || character == 0x3000;
	}

	/** 모든 {@code White_Space} 문자를 지운다. */
	public static String removeAll(String value) {
		return ANY.matcher(value).replaceAll("");
	}
}
