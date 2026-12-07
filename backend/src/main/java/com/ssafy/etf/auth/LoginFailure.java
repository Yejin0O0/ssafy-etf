package com.ssafy.etf.auth;

import java.time.Instant;

/**
 * 이메일 하나의 로그인 실패 기록 (MVP-A02).
 *
 * @param failCount 연속 실패 횟수
 * @param lockedUntil 잠금이 풀리는 시각. 잠기지 않았으면 {@code null}
 */
public record LoginFailure(int failCount, Instant lockedUntil) {

	boolean isLocked(Instant now) {
		return lockedUntil != null && now.isBefore(lockedUntil);
	}

	/** 잠금이 풀린 기록은 1번째 실패부터 다시 센다 */
	int nextFailCount(Instant now) {
		return lockedUntil != null && !isLocked(now) ? 1 : failCount + 1;
	}
}
