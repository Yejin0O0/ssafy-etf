package com.ssafy.etf.member;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import com.ssafy.etf.global.config.PasswordEncoderConfig;

/**
 * 이메일 계정 비밀번호 규칙 (MVP-A01). 8~64자(UTF-8 72바이트 이하), 영문과 숫자 각각 1자 이상, 특수문자는 넣어도 되고 안 넣어도 된다.
 * 이메일과 같은 비밀번호는 영문 대소문자를 무시하고 거절한다. 비밀번호 재설정(MVP-A04)도 같은 규칙을 쓴다.
 */
public final class PasswordRule {

	static final int MIN_LENGTH = 8;
	/** 탈퇴 요청 등 다른 요청의 비밀번호 상한도 이 값을 코드 포인트 기준으로 쓴다. */
	public static final int MAX_LENGTH = 64;
	/** 저장 방식(BCrypt)이 비교하는 최대 길이와 같아야 로그인·탈퇴에서 거절되지 않는다. */
	private static final int MAX_UTF8_BYTES = PasswordEncoderConfig.BCRYPT_MAX_BYTES;
	private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
	private static final Pattern DIGIT = Pattern.compile("[0-9]");

	private PasswordRule() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param email 이 비밀번호로 가입하는 이메일
	 * @return 규칙에 맞으면 {@code true}
	 */
	public static boolean isValid(String password, Email email) {
		if (password == null) {
			return false;
		}
		int length = password.codePointCount(0, password.length());
		return length >= MIN_LENGTH && length <= MAX_LENGTH
			&& password.getBytes(StandardCharsets.UTF_8).length <= MAX_UTF8_BYTES
			&& LETTER.matcher(password).find()
			&& DIGIT.matcher(password).find()
			&& !Email.of(password).value().equals(email.value());
	}
}
