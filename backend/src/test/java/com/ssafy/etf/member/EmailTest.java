package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 이메일 정규화 (MVP-A01).
 */
class EmailTest {

	@Test
	@DisplayName("대소문자와 앞뒤 공백만 다른 이메일은 같은 이메일로 취급한다")
	void treatsCaseAndSurroundingSpacesAsSameEmail() {
		assertThat(Email.of(" User@Example.com ")).isEqualTo(Email.of("user@example.com"));
		assertThat(Email.of("User@Example.com").value()).isEqualTo("user@example.com");
	}

	@Test
	@DisplayName("+ 별칭과 점(.)은 바꾸지 않는다")
	void keepsPlusAliasAndDots() {
		assertThat(Email.of("First.Last+etf@Example.com").value()).isEqualTo("first.last+etf@example.com");
		assertThat(Email.of("firstlast@example.com")).isNotEqualTo(Email.of("first.last@example.com"));
	}
}
