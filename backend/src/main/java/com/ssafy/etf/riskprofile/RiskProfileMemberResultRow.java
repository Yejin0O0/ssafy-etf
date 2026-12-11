package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;

/**
 * {@code risk_profile_result} 한 행.
 *
 * @param completedAt UTC
 */
public record RiskProfileMemberResultRow(String profileType, String investmentPeriod, String interestTopic,
	int questionVersion, LocalDateTime completedAt, long version) {
}
