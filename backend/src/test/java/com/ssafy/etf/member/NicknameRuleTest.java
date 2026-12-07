package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NicknameRuleTest {

	@ParameterizedTest
	@ValueSource(strings = {"ab", "가나", "etf투자자", "Etf123", "열글자닉네임입니다요"})
	@DisplayName("2~10자 한글·영문·숫자 닉네임은 규칙에 맞는다")
	void acceptsValidNickname(String nickname) {
		assertThat(NicknameRule.check(nickname)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "a", "가"})
	@DisplayName("2자보다 짧은 닉네임은 TOO_SHORT")
	void rejectsTooShort(String nickname) {
		assertThat(NicknameRule.check(nickname)).contains(NicknameUnavailableReason.TOO_SHORT);
	}

	@Test
	@DisplayName("10자보다 긴 닉네임은 TOO_LONG")
	void rejectsTooLong() {
		assertThat(NicknameRule.check("열한글자닉네임입니다요")).contains(NicknameUnavailableReason.TOO_LONG);
	}

	@ParameterizedTest
	@ValueSource(strings = {"etf 투자", " etf", "etf!", "투자_왕", "ㅋㅋㅋ", "투자😀"})
	@DisplayName("공백·특수문자·자모만 쓴 한글은 INVALID_FORMAT")
	void rejectsInvalidCharacters(String nickname) {
		assertThat(NicknameRule.check(nickname)).contains(NicknameUnavailableReason.INVALID_FORMAT);
	}

}
