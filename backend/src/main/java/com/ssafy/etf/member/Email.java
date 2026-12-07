package com.ssafy.etf.member;

import java.util.Objects;

/**
 * 정규화한 이메일 (MVP-A01). 앞뒤 공백을 지우고 영문만 소문자로 바꾼다. {@code +} 별칭과 점(.)은 그대로 둔다.
 * 가입·중복 확인·로그인·로그인 잠금·비밀번호 찾기에 이 값을 쓴다.
 *
 * @param value 정규화한 이메일
 */
public record Email(String value) {

	public Email {
		value = normalize(value);
	}

	public static Email of(String raw) {
		return new Email(raw);
	}

	private static String normalize(String raw) {
		Objects.requireNonNull(raw, "raw");
		String stripped = raw.strip();
		StringBuilder normalized = new StringBuilder(stripped.length());
		for (int i = 0; i < stripped.length(); i++) {
			char ch = stripped.charAt(i);
			normalized.append(ch >= 'A' && ch <= 'Z' ? (char)(ch + ('a' - 'A')) : ch);
		}
		return normalized.toString();
	}
}
