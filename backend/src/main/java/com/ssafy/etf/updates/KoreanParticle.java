package com.ssafy.etf.updates;

/**
 * 앞말의 끝소리에 맞춘 조사 (updates-content.md 3절, 규칙은 CMP-03 보충의 지수명 조사와 같다). 끝 기호(따옴표·괄호·공백 등)는 건너뛰고 마지막 한글·숫자·
 * 영문으로 고른다. 숫자는 읽는 소리, 영문은 알파벳 이름(KOSPI → '피')으로 읽는다. FE {@code objectParticle}과 같은 규칙이다.
 */
final class KoreanParticle {

	private static final int HANGUL_FIRST = 0xAC00;
	private static final int HANGUL_LAST = 0xD7A3;
	/** 한글 받침 ㄹ의 종성 번호 */
	private static final int RIEUL = 8;
	/** 끝소리에 받침이 있는 숫자: 0(영), 1(일), 3(삼), 6(육), 7(칠), 8(팔) */
	private static final String DIGITS_WITH_FINAL = "013678";
	/** 끝소리가 ㄹ인 숫자: 1(일), 7(칠), 8(팔) */
	private static final String DIGITS_WITH_RIEUL = "178";
	/** 알파벳 이름의 끝소리에 받침이 있는 글자: L(엘), M(엠), N(엔), R(알) */
	private static final String LETTERS_WITH_FINAL = "LMNR";
	/** 알파벳 이름의 끝소리가 ㄹ인 글자: L(엘), R(알) */
	private static final String LETTERS_WITH_RIEUL = "LR";

	private KoreanParticle() {
		// 인스턴스를 만들지 않는다
	}

	/** 주격 조사 '이' 또는 '가' */
	static String subject(String word) {
		return hasFinal(word) ? "이" : "가";
	}

	/** 목적격 조사 '을' 또는 '를' */
	static String object(String word) {
		return hasFinal(word) ? "을" : "를";
	}

	/** 방향 조사 '으로' 또는 '로'. 받침이 없거나 ㄹ 받침이면 '로'다 */
	static String direction(String word) {
		return hasFinal(word) && !hasRieulFinal(word) ? "으로" : "로";
	}

	private static boolean hasFinal(String word) {
		int last = lastReadable(word);
		if (last < 0) {
			return true;
		}
		if (isHangul(last)) {
			return (last - HANGUL_FIRST) % 28 != 0;
		}
		if (Character.isDigit(last)) {
			return DIGITS_WITH_FINAL.indexOf(last) >= 0;
		}
		return LETTERS_WITH_FINAL.indexOf(Character.toUpperCase(last)) >= 0;
	}

	private static boolean hasRieulFinal(String word) {
		int last = lastReadable(word);
		if (last < 0) {
			return false;
		}
		if (isHangul(last)) {
			return (last - HANGUL_FIRST) % 28 == RIEUL;
		}
		if (Character.isDigit(last)) {
			return DIGITS_WITH_RIEUL.indexOf(last) >= 0;
		}
		return LETTERS_WITH_RIEUL.indexOf(Character.toUpperCase(last)) >= 0;
	}

	/** 마지막 한글·숫자(0~9)·영문 글자. 없으면 -1 */
	private static int lastReadable(String word) {
		for (int i = word.length() - 1; i >= 0; i--) {
			char ch = word.charAt(i);
			if (isHangul(ch) || (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) {
				return ch;
			}
		}
		return -1;
	}

	private static boolean isHangul(int ch) {
		return ch >= HANGUL_FIRST && ch <= HANGUL_LAST;
	}
}
