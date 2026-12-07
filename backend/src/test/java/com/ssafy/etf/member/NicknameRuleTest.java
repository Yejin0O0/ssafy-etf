package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 닉네임 규칙: 2~10자 한글·영문·숫자 (MVP-A01).
 */
class NicknameRuleTest {

	@ParameterizedTest
	@ValueSource(strings = {"가나", "abcdefghij", "Etf투자자123", "가나다라마바사아자차"})
	@DisplayName("2~10자 한글·영문·숫자 닉네임은 쓸 수 있다")
	void acceptsValidNickname(String nickname) {
		assertThat(NicknameRule.check(nickname)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"가|TOO_SHORT",
		"가나다라마바사아자차카|TOO_LONG",
		"abcdefghijk|TOO_LONG",
		"닉 네임|INVALID_CHARACTER",
		"닉네임!|INVALID_CHARACTER",
		"ㅋㅋㅋ|INVALID_CHARACTER"})
	@DisplayName("1자·11자·공백·특수문자 닉네임은 쓸 수 없고 그 이유를 준다")
	void rejectsInvalidNicknameWithReason(String nickname, NicknameUnavailableReason reason) {
		assertThat(NicknameRule.check(nickname)).contains(reason);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " "})
	@DisplayName("빈 닉네임은 너무 짧다")
	void rejectsBlankNickname(String nickname) {
		assertThat(NicknameRule.check(nickname)).isPresent();
	}
}
