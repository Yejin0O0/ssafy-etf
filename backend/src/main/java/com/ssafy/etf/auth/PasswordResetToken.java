package com.ssafy.etf.auth;

import java.time.Instant;

/**
 * 비밀번호 재설정 링크의 증표 한 건 (ERD 2. 인증 보조 {@code password_reset_token}).
 *
 * @param email 증표 주인의 이메일 계정 이메일(정규화한 값)
 */
public record PasswordResetToken(long id, long memberId, String email, Instant expiresAt, Instant usedAt) {

	/** 30분 안이고 아직 쓰지 않았으면 {@code true} */
	boolean isUsable(Instant now) {
		return usedAt == null && now.isBefore(expiresAt);
	}
}
