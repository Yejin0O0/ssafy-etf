package com.ssafy.etf.member;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 닉네임 형식 규칙 (MVP-A01). 2~10자, 한글(완성형 가~힣)·영문·숫자만 쓴다. 중복은 영문 대소문자를 무시하고 본다.
 */
public final class NicknameRule {

	static final int MIN_LENGTH = 2;
	static final int MAX_LENGTH = 10;
	private static final Pattern ALLOWED = Pattern.compile("[가-힣A-Za-z0-9]+");

	private NicknameRule() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @return 규칙에 맞지 않으면 그 이유. 맞으면 비어 있다. 중복은 여기서 보지 않는다
	 */
	public static Optional<NicknameUnavailableReason> check(String nickname) {
		int length = nickname.codePointCount(0, nickname.length());
		if (length < MIN_LENGTH) {
			return Optional.of(NicknameUnavailableReason.TOO_SHORT);
		}
		if (length > MAX_LENGTH) {
			return Optional.of(NicknameUnavailableReason.TOO_LONG);
		}
		if (!ALLOWED.matcher(nickname).matches()) {
			return Optional.of(NicknameUnavailableReason.INVALID_FORMAT);
		}
		return Optional.empty();
	}

}
