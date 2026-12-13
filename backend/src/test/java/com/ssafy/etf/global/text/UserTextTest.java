package com.ssafy.etf.global.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MVP-C03·C04·C07·C08 공통 글자 수와 공백 처리. FE {@code userText.spec.ts}와 같은 예시를 쓴다 */
class UserTextTest {

	private static final String FAMILY = "👨‍👩‍👧‍👦";

	@Test
	@DisplayName("CRLF와 CR은 LF로 바꾸고 가운데 공백·줄바꿈은 남긴다")
	void normalizesLineBreaksAndKeepsInnerSpaces() {
		assertThat(UserText.normalize("가\r\n나\r다  라\n\n마")).isEqualTo("가\n나\n다  라\n\n마");
	}

	@Test
	@DisplayName("앞뒤의 Unicode White_Space를 지운다. Java strip()이 남기는 NBSP·U+202F와 JS trim()이 남기는 NEL도 지운다")
	void stripsUnicodeWhiteSpaceAtBothEnds() {
		assertThat(UserText.normalize(" \t\r\n　  \u0085제목\u0085  　\n "))
			.isEqualTo("제목");
	}

	@Test
	@DisplayName("앞뒤의 BOM·U+001F·제로폭 공백은 White_Space가 아니라 남긴다")
	void keepsNonWhiteSpaceControlsAtBothEnds() {
		assertThat(UserText.normalize("﻿\u001f​제목​\u001f﻿"))
			.isEqualTo("﻿\u001f​제목​\u001f﻿");
	}

	@Test
	@DisplayName("공백만 있으면 빈 값이 된다")
	void blankBecomesEmpty() {
		assertThat(UserText.normalize(" 　\r\n ")).isEmpty();
	}

	@Test
	@DisplayName("길이는 코드 포인트로 센다: 가49+😀는 50, 가44+가족 이모지는 51")
	void countsCodePoints() {
		assertThat(UserText.length("가".repeat(49) + "😀")).isEqualTo(50);
		assertThat(UserText.length("가".repeat(50) + "😀")).isEqualTo(51);
		assertThat(UserText.length("가".repeat(44) + FAMILY)).isEqualTo(51);
	}

	@Test
	@DisplayName("줄바꿈을 LF로 바꾼 뒤 센다: CRLF는 1자다")
	void countsAfterLineBreakNormalization() {
		String body = "가".repeat(1000) + "\r\n" + "나".repeat(999);
		assertThat(UserText.length(UserText.normalize(body))).isEqualTo(2000);
	}
}
