package com.ssafy.etf.member;

/**
 * 닉네임을 쓸 수 있는지와, 쓸 수 없으면 그 이유.
 *
 * @param available 쓸 수 있으면 {@code true}
 * @param reason 쓸 수 없는 이유. 쓸 수 있으면 {@code null}
 */
public record NicknameAvailability(boolean available, NicknameUnavailableReason reason) {

	public static final NicknameAvailability AVAILABLE = new NicknameAvailability(true, null);

	public static NicknameAvailability unavailable(NicknameUnavailableReason reason) {
		return new NicknameAvailability(false, reason);
	}
}
