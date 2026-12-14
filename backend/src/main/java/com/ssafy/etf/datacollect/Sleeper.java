package com.ssafy.etf.datacollect;

import java.time.Duration;

/**
 * 배치가 호출 간격과 재시도 간격만큼 기다린다. 테스트는 기다리지 않고 기록만 하는 것으로 바꾼다.
 */
@FunctionalInterface
public interface Sleeper {

	void sleep(Duration duration);

	/** 실제로 스레드를 재운다. 인터럽트되면 인터럽트 상태를 되살리고 작업을 멈춘다 */
	static Sleeper thread() {
		return duration -> {
			try {
				Thread.sleep(duration);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("배치 대기 중 인터럽트", e);
			}
		};
	}
}
