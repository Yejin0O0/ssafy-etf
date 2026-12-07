package com.ssafy.etf.member;

/**
 * 닉네임을 쓸 수 없는 이유 (MVP-A01). 닉네임 사용 가능 여부 응답의 {@code reason}으로 나간다.
 */
public enum NicknameUnavailableReason {
	/** 2자보다 짧다 */
	TOO_SHORT,
	/** 10자보다 길다 */
	TOO_LONG,
	/** 한글·영문·숫자 말고 다른 글자(공백·특수문자 등)가 있다 */
	INVALID_CHARACTER,
	/** 다른 회원이 쓰고 있다(영문 대소문자 무시) */
	DUPLICATED
}
