package com.ssafy.etf.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 테스트에서 시각을 앞으로 돌리는 {@link Clock}. 다른 스레드에서 읽어도 돌린 시각이 보이고, 몇 번 읽혔는지 센다.
 */
public class MutableClock extends Clock {

	private volatile Instant now;
	private final AtomicInteger reads = new AtomicInteger();

	public MutableClock(Instant now) {
		this.now = now;
	}

	public synchronized void advance(Duration duration) {
		now = now.plus(duration);
	}

	/** 지금까지 {@link #instant()}가 불린 횟수. 다른 스레드가 시각을 읽었는지 기다릴 때 쓴다 */
	public int reads() {
		return reads.get();
	}

	@Override
	public Instant instant() {
		reads.incrementAndGet();
		return now;
	}

	@Override
	public ZoneId getZone() {
		return ZoneOffset.UTC;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return this;
	}
}
