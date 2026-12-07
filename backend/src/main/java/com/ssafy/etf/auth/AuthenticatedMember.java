package com.ssafy.etf.auth;

import com.ssafy.etf.member.MemberRole;

/**
 * Access 토큰으로 확인한 현재 회원. 컨트롤러는 {@code @AuthenticationPrincipal}로 받는다.
 * 요청 경로나 본문의 회원 ID를 인증 근거로 쓰지 않는다 (API 규약 9절).
 *
 * @param memberId 회원 ID
 * @param role 역할
 * @param familyId 로그인 묶음 ID
 */
public record AuthenticatedMember(long memberId, MemberRole role, String familyId) {
}
