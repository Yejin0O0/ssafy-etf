package com.ssafy.etf.member;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 닉네임 형식 규칙 (MVP-A01): 2~10자, 한글(완성형)·영문·숫자만. 중복 확인은 {@link MemberService}가 한다.
 */
public final class NicknameRule {

	static final int MIN_LENGTH = 2;
	static final int MAX_LENGTH = 10;
	private static final Pattern ALLOWED = Pattern.compile("[가-힣A-Za-z0-9]+");

	private NicknameRule() {
	}

	/**
	 * @return 쓸 수 없으면 그 이유, 쓸 수 있으면 빈 값
	 */
	public static Optional<NicknameUnavailableReason> check(String nickname) {
		int length = nickname == null ? 0 : nickname.codePointCount(0, nickname.length());
		if (length < MIN_LENGTH) {
			return Optional.of(NicknameUnavailableReason.TOO_SHORT);
		}
		if (length > MAX_LENGTH) {
			return Optional.of(NicknameUnavailableReason.TOO_LONG);
		}
		if (!ALLOWED.matcher(nickname).matches()) {
			return Optional.of(NicknameUnavailableReason.INVALID_CHARACTER);
		}
		return Optional.empty();
	}
}
