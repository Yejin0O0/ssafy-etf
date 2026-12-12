package com.ssafy.etf.riskprofile;

/**
 * 지표 이벤트 한 건 (MVP-T11). 종류마다 쓰는 값만 채우고 나머지는 null이다.
 * 시도 ID는 시작·결과 도달에만 채워 시도마다 한 번만 남긴다(ERD 3-2).
 *
 * @param channel 유입 채널(공유 링크의 ref). 칼럼 {@code ref}
 * @param shareChannel 공유 방식. 칼럼 {@code share_channel}
 */
public record RiskProfileEvent(String eventType, String attemptId, String entryPath, String channel,
	String shareChannel, String etfTicker) {

	public static final String TEST_START = "test_start";
	public static final String RESULT_REACHED = "result_reached";
	public static final String SHARE_CLICK = "share_click";
	public static final String SHARE_VIEW = "share_view";
	public static final String CANDIDATE_CLICK = "candidate_click";

	public static RiskProfileEvent testStart(String attemptId, String entryPath, String channel) {
		return new RiskProfileEvent(TEST_START, attemptId, entryPath, channel, null, null);
	}

	public static RiskProfileEvent resultReached(String attemptId) {
		return new RiskProfileEvent(RESULT_REACHED, attemptId, null, null, null, null);
	}

	public static RiskProfileEvent shareClick(String shareChannel) {
		return new RiskProfileEvent(SHARE_CLICK, null, null, null, shareChannel, null);
	}

	public static RiskProfileEvent shareView(String channel) {
		return new RiskProfileEvent(SHARE_VIEW, null, null, channel, null, null);
	}

	public static RiskProfileEvent candidateClick(String etfTicker) {
		return new RiskProfileEvent(CANDIDATE_CLICK, null, null, null, null, etfTicker);
	}
}
