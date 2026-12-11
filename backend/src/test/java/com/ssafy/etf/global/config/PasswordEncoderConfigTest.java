package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordEncoderConfigTest {

	private final PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();

	@ParameterizedTest
	@ValueSource(strings = {"a1", "a1가나다", "a1😀😀"})
	@DisplayName("ASCII·한글·이모지를 섞은 UTF-8 72바이트 비밀번호는 맞고, 뒤에 1바이트를 더하면 맞지 않는다")
	void matchesUpTo72BytesOnly(String head) {
		String password = head + "b".repeat(72 - utf8Bytes(head));
		assertThat(utf8Bytes(password)).isEqualTo(72);
		String hash = encoder.encode(password);

		assertThat(encoder.matches(password, hash)).isTrue();
		assertThat(encoder.matches(password + "c", hash)).isFalse();
		assertThat(encoder.matches(password + "가", hash)).isFalse();
	}

	@Test
	@DisplayName("앞 72바이트가 같아도 한글·이모지로 72바이트를 넘긴 비밀번호는 맞지 않는다")
	void rejectsMultiByteOverflow() {
		String password = "a1" + "가".repeat(23) + "b";
		String hash = encoder.encode(password);

		assertThat(encoder.matches(password + "😀", hash)).isFalse();
	}

	@Test
	@DisplayName("72바이트를 넘는 비밀번호는 해시로 만들지 않는다")
	void refusesToEncodeOver72Bytes() {
		assertThatThrownBy(() -> encoder.encode("a1" + "가".repeat(24)))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("기본 BCrypt로 저장한 기존 회원 해시도 같은 비밀번호로 맞는다")
	void matchesExistingBcryptHash() {
		String password = "a1" + "가".repeat(23) + "b";
		String existingHash = new BCryptPasswordEncoder().encode(password);

		assertThat(existingHash).startsWith("$2a$10$");
		assertThat(encoder.matches(password, existingHash)).isTrue();
		assertThat(encoder.matches("wrong-password1", existingHash)).isFalse();
	}

	@Test
	@DisplayName("비밀번호나 해시가 없으면 맞지 않는다")
	void nullDoesNotMatch() {
		String hash = encoder.encode("password1");

		assertThat(encoder.matches(null, hash)).isFalse();
		assertThat(encoder.matches("password1", null)).isFalse();
	}

	private static int utf8Bytes(String value) {
		return value.getBytes(StandardCharsets.UTF_8).length;
	}
}
