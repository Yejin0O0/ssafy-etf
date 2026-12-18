package com.ssafy.etf.updates;

import java.time.Duration;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.ssafy.etf.datacollect.Sleeper;

/**
 * 출처 하나의 호출 간격과 재시도 (data-pipeline.md '호출 간격과 설정'). 부르기 전마다 간격만큼 기다린다.
 * ① 일시적 실패는 간격을 두 배씩 늘리며 3번까지 다시 부르고, 그 밖의 실패는 바로 던진다.
 */
public class UpdateCaller {

	private static final Logger log = LoggerFactory.getLogger(UpdateCaller.class);

	static final int MAX_RETRIES = 3;

	private final String source;
	private final Duration interval;
	private final Duration retryBackoff;
	private final Sleeper sleeper;

	public UpdateCaller(String source, Duration interval, Duration retryBackoff, Sleeper sleeper) {
		this.source = source;
		this.interval = interval;
		this.retryBackoff = retryBackoff;
		this.sleeper = sleeper;
	}

	public <T> T call(String what, Supplier<T> request) {
		Duration backoff = retryBackoff;
		for (int retry = 0;; retry++) {
			sleeper.sleep(interval);
			try {
				return request.get();
			} catch (UpdateCallException e) {
				if (!e.isTransient() || retry >= MAX_RETRIES) {
					throw e;
				}
				log.warn("{} 호출 실패, 다시 시도한다: call={}, retry={}, reason={}", source, what, retry + 1,
					e.getMessage());
				sleeper.sleep(backoff);
				backoff = backoff.multipliedBy(2);
			}
		}
	}
}
