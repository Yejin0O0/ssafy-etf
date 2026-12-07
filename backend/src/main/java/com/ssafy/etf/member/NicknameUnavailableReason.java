package com.ssafy.etf.member;

/**
 * 닉네임을 쓸 수 없는 이유 (MVP-A01). 앞의 셋은 API 규약 7절 필드 검증 오류 코드와 이름이 같다.
 */
public enum NicknameUnavailableReason {
	/** 2자보다 짧다 */
	TOO_SHORT,
	/** 10자보다 길다 */
	TOO_LONG,
	/** 한글(완성형)·영문·숫자 말고 다른 글자가 있다. 공백·특수문자·자모만 쓴 한글 */
	INVALID_FORMAT,
	/** 다른 회원이 쓰고 있다(영문 대소문자 무시) */
	DUPLICATED
}
