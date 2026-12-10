package com.ssafy.etf.global.text;

import static org.assertj.core.api.Assertions.*;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class UnicodeWhiteSpaceTest {

	@Test
	void stripsExactlyTheUnicodeWhiteSpaceSet() {
		Pattern whitespace = Pattern.compile("\\p{IsWhite_Space}");
		for (int codePoint = 0; codePoint <= Character.MAX_CODE_POINT; codePoint++) {
			String character = new String(Character.toChars(codePoint));
			String expected = whitespace.matcher(character).matches() ? "x" : character + "x" + character;
			assertThat(UnicodeWhiteSpace.strip(character + "x" + character)).isEqualTo(expected);
		}
	}

	@Test
	void preservesInternalWhitespaceAndHandlesLongInput() {
		String input = "a" + " ".repeat(100_000) + "b";
		assertThat(UnicodeWhiteSpace.strip("\u3000" + input + "\u00a0")).isEqualTo(input);
		assertThat(UnicodeWhiteSpace.strip(" ".repeat(100_000))).isEmpty();
	}
}
