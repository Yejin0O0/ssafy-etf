package com.ssafy.etf.member;

import java.util.Locale;
import java.util.Objects;

/**
 * 정규화한 이메일 (MVP-A01). 가입·중복 확인·로그인 등 이메일을 다루는 곳은 모두 이 값을 쓴다.
 * 앞뒤 공백을 지우고 영문을 소문자로 바꾼다. {@code +} 별칭과 점(.)은 바꾸지 않는다.
 *
 * @param value 정규화한 이메일
 */
public record Email(String value) {

	public Email {
		Objects.requireNonNull(value, "email");
		value = value.strip().toLowerCase(Locale.ROOT);
	}

	public static Email of(String raw) {
		return new Email(raw);
	}
}
