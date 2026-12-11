package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordRuleTest {

	private static final Email EMAIL = Email.of("user@example.com");

	@Test
	@DisplayName("한글과 이모지의 UTF-8 72바이트 경계는 허용하고 초과하면 거절한다")
	void checksUtf8ByteLimit() {
		assertThat(PasswordRule.isValid("a1" + "가".repeat(23), EMAIL)).isTrue();
		assertThat(PasswordRule.isValid("a1b" + "가".repeat(23), EMAIL)).isTrue();
		assertThat(PasswordRule.isValid("a1bc" + "가".repeat(23), EMAIL)).isFalse();
		assertThat(PasswordRule.isValid("a1" + "가".repeat(24), EMAIL)).isFalse();
		assertThat(PasswordRule.isValid("a1bc" + "😀".repeat(17), EMAIL)).isTrue();
		assertThat(PasswordRule.isValid("a1bcd" + "😀".repeat(17), EMAIL)).isFalse();
	}

	@Test
	@DisplayName("영문과 숫자를 넣은 8자와 64자 비밀번호는 규칙에 맞는다")
	void acceptsBoundaryLengths() {
		assertThat(PasswordRule.isValid("abcd1234", EMAIL)).isTrue();
		assertThat(PasswordRule.isValid("a1".repeat(32), EMAIL)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"abc!1234", "Pass word 1", "비밀번호abc123"})
	@DisplayName("특수문자·공백·다른 글자는 있어도 되고 없어도 된다")
	void allowsOptionalSpecialCharacters(String password) {
		assertThat(PasswordRule.isValid(password, EMAIL)).isTrue();
	}

	@Test
	@DisplayName("7자와 65자 비밀번호는 규칙에 맞지 않는다")
	void rejectsOutOfRangeLength() {
		assertThat(PasswordRule.isValid("abc1234", EMAIL)).isFalse();
		assertThat(PasswordRule.isValid("a1".repeat(32) + "a", EMAIL)).isFalse();
	}

	@Test
	@DisplayName("숫자만 또는 영문만 쓴 비밀번호는 규칙에 맞지 않는다")
	void requiresLetterAndDigit() {
		assertThat(PasswordRule.isValid("12345678", EMAIL)).isFalse();
		assertThat(PasswordRule.isValid("abcdefgh", EMAIL)).isFalse();
		assertThat(PasswordRule.isValid("!@#$%^&*", EMAIL)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {"user1@example.com", "User1@Example.COM"})
	@DisplayName("이메일과 같은 비밀번호는 영문 대소문자를 무시하고 거절한다")
	void rejectsPasswordSameAsEmail(String password) {
		Email email = Email.of("user1@example.com");

		assertThat(PasswordRule.isValid(password, email)).isFalse();
		assertThat(PasswordRule.isValid(password, Email.of("other1@example.com"))).isTrue();
	}

	@Test
	@DisplayName("비밀번호가 없으면 규칙에 맞지 않는다")
	void rejectsNull() {
		assertThat(PasswordRule.isValid(null, EMAIL)).isFalse();
	}
}
