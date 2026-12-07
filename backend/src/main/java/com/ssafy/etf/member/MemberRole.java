package com.ssafy.etf.member;

/**
 * 회원 역할 (인증 설계 01). 가입은 모두 USER다. ADMIN은 DB에서 바꾼다(로컬 DB 구축 7절).
 */
public enum MemberRole {
	USER,
	ADMIN
}
