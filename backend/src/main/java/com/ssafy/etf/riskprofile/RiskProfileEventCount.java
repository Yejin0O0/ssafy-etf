package com.ssafy.etf.riskprofile;

/**
 * 기간 안 이벤트를 종류·진입 경로·유입 채널로 묶은 개수. 지표 계산에만 쓴다.
 */
public record RiskProfileEventCount(String eventType, String entryPath, String channel, long count) {
}
