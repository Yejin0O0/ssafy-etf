package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmailTest {

	@Test
	@DisplayName("대소문자만 다른 이메일은 같은 이메일이다")
	void ignoresCase() {
		assertThat(Email.of("User@Example.com")).isEqualTo(Email.of("user@example.com"));
		assertThat(Email.of("User@Example.com").value()).isEqualTo("user@example.com");
	}

	@Test
	@DisplayName("생성자로 만들어도 정규화한다")
	void normalizesInConstructor() {
		assertThat(new Email(" User@Example.com ").value()).isEqualTo("user@example.com");
	}

	@Test
	@DisplayName("앞뒤 공백을 지운다")
	void stripsSurroundingSpaces() {
		assertThat(Email.of("  user@example.com\t").value()).isEqualTo("user@example.com");
	}

	@Test
	@DisplayName("+ 별칭과 점은 바꾸지 않는다")
	void keepsAliasAndDots() {
		assertThat(Email.of("First.Last+etf@Example.com").value()).isEqualTo("first.last+etf@example.com");
	}

	@Test
	@DisplayName("영문이 아닌 글자는 소문자로 바꾸지 않는다")
	void lowercasesOnlyAsciiLetters() {
		assertThat(Email.of("ÄBC@Example.com").value()).isEqualTo("Äbc@example.com");
	}
}
