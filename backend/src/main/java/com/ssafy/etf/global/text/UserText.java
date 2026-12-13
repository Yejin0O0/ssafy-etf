package com.ssafy.etf.global.text;

/**
 * 사용자가 쓴 글(게시글 제목·본문, 댓글)의 공통 정리와 길이 계산 (MVP-C03·C04·C07·C08 공통 규칙).
 * FE {@code shared/format/userText.ts}와 같은 순서·같은 문자 집합으로 처리한다.
 */
public final class UserText {

	private UserText() {
		// 정적 함수만 둔다
	}

	/** CRLF·CR을 LF로 바꾸고 양 끝의 {@code White_Space}를 지운다. 가운데 공백과 줄바꿈은 둔다. */
	public static String normalize(String value) {
		return UnicodeWhiteSpace.strip(value.replace("\r\n", "\n").replace('\r', '\n'));
	}

	/** 코드 포인트 수. DB {@code VARCHAR}(utf8mb4) 길이와 같은 단위다. */
	public static int length(String value) {
		return value.codePointCount(0, value.length());
	}
}
