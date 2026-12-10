package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;

/**
 * 응답 로그 한 행 (ERD 3-2).
 *
 * @param memberId 회원이면 회원 ID, 비회원이거나 탈퇴했으면 null
 * @param answers 문항 ID → 선택지 ID JSON
 * @param createdAt UTC
 */
public record RiskProfileResponseLogRow(String attemptId, Long memberId, String resultId, String answers,
	String profileType, int questionVersion, LocalDateTime createdAt) {
}
