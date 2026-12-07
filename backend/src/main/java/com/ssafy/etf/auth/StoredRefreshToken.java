package com.ssafy.etf.auth;

import java.time.Instant;

import com.ssafy.etf.member.MemberRole;

/**
 * 저장된 Refresh 토큰 한 건과 그 묶음의 상태.
 *
 * @param id 행 ID
 * @param memberId 회원 ID
 * @param role 회원의 지금 역할
 * @param familyId 로그인 묶음 ID
 * @param usedAt 재발급에 쓴 시각. 안 썼으면 {@code null}
 * @param expiresAt 만료 시각(발급 + 7일)
 * @param familyRevoked 묶음이 끝났으면 {@code true}
 */
public record StoredRefreshToken(long id, long memberId, MemberRole role, String familyId, Instant usedAt,
	Instant expiresAt, boolean familyRevoked) {
}
