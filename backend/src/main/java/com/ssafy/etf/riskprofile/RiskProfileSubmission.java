package com.ssafy.etf.riskprofile;

import java.util.List;

/**
 * 테스트 제출 하나 (MVP-T04·T10).
 *
 * @param attemptId 시도 ID. 시작 버튼을 누를 때마다 FE가 새로 만든다
 * @param entryPath 진입 경로 home / share
 * @param channel 유입 채널 share / copy. 없으면 null
 */
public record RiskProfileSubmission(String attemptId, int questionVersion, List<RiskProfileAnswer> answers,
	String entryPath, String channel) {

	public RiskProfileSubmission {
		answers = List.copyOf(answers);
	}
}
