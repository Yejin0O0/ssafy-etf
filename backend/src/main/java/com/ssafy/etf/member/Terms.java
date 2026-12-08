package com.ssafy.etf.member;

/**
 * 가입 때 동의받는 약관 (MVP-A01, ERD {@code member.terms_version}). 이용약관과 개인정보 수집·이용을 한 묶음 버전으로 본다.
 * 만 14세 이상은 확인만 하고 저장하지 않는다.
 */
public final class Terms {

	/** 지금 동의받는 약관 버전. 약관을 바꾸면 이 값을 올린다 */
	public static final String CURRENT_VERSION = "2026-12-08";

	private Terms() {
		// 인스턴스를 만들지 않는다
	}
}
