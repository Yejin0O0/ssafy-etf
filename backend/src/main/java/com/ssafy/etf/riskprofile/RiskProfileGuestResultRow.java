package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;

/**
 * 결과 이전이 확인하는 {@code risk_profile_guest_result}의 열.
 *
 * @param createdAt UTC
 * @param claimedMemberId 이전한 회원. 이전하지 않았으면 null
 */
public record RiskProfileGuestResultRow(String resultId, LocalDateTime createdAt, Long claimedMemberId) {
}
