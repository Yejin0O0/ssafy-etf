package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 지표 이벤트 쓰기를 요청자 IP마다 제한한다 (MVP-T11 보충, Issue #166). 서버가 1대라(ADR 0007) 메모리에서 센다. 서버를 다시
 * 켜면 처음부터 센다.
 * <ul>
 * <li>같은 IP는 1분(고정 창)에 {@code etf.risk-profile.event.write-limit-per-minute}건까지 남긴다.</li>
 * <li>같은 IP·같은 유입 채널의 공유 화면 조회는 10초 안에 다시 오면 남기지 않는다.</li>
 * </ul>
 */
@Component
public class RiskProfileEventWriteLimiter {

	static final Duration WINDOW = Duration.ofMinutes(1);
	static final Duration SHARE_VIEW_REPEAT = Duration.ofSeconds(10);

	private final Clock clock;
	private final int limitPerMinute;
	private final Map<String, Window> windows = new HashMap<>();
	private final Map<String, Instant> shareViews = new HashMap<>();
	private Instant nextSweep;

	public RiskProfileEventWriteLimiter(Clock clock,
		@Value("${etf.risk-profile.event.write-limit-per-minute:60}")
		int limitPerMinute) {
		if (limitPerMinute < 1) {
			// 0이나 음수면 모든 이벤트를 204로 버려 지표가 몰래 0이 된다
			throw new IllegalArgumentException("지표 이벤트 쓰기 한도는 1 이상이어야 합니다: " + limitPerMinute);
		}
		this.clock = clock;
		this.limitPerMinute = limitPerMinute;
	}

	/**
	 * @return 남겨도 되면 true. false면 저장하지 않는다
	 */
	public synchronized boolean tryAcquire(String clientIp, RiskProfileEvent event) {
		Instant now = clock.instant();
		sweep(now);
		String shareViewKey = RiskProfileEvent.SHARE_VIEW.equals(event.eventType())
			? clientIp + "|" + event.channel()
			: null;
		if (shareViewKey != null) {
			Instant last = shareViews.get(shareViewKey);
			if (last != null && now.isBefore(last.plus(SHARE_VIEW_REPEAT))) {
				return false;
			}
		}
		Window window = windows.get(clientIp);
		if (window == null || window.isOver(now)) {
			window = new Window(now);
			windows.put(clientIp, window);
		}
		if (window.count >= limitPerMinute) {
			return false;
		}
		window.count++;
		if (shareViewKey != null) {
			shareViews.put(shareViewKey, now);
		}
		return true;
	}

	/** 지금 기억하는 IP·공유 화면 조회 수. 테스트용 */
	synchronized int trackedKeys() {
		return windows.size() + shareViews.size();
	}

	/** 1분마다 끝난 창과 지난 공유 화면 조회를 지워 IP가 늘어도 메모리가 쌓이지 않게 한다 */
	private void sweep(Instant now) {
		if (nextSweep != null && now.isBefore(nextSweep)) {
			return;
		}
		windows.values().removeIf(window -> window.isOver(now));
		shareViews.values().removeIf(last -> !now.isBefore(last.plus(SHARE_VIEW_REPEAT)));
		nextSweep = now.plus(WINDOW);
	}

	private static final class Window {

		private final Instant start;
		private int count;

		private Window(Instant start) {
			this.start = start;
		}

		private boolean isOver(Instant now) {
			return !now.isBefore(start.plus(WINDOW));
		}
	}
}
