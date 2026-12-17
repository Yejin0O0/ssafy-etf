package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 정규화한 검색어별 해석 캐시 (MVP-L10 보충 좁히기와 정렬, ADR 0036, Issue #310).
 */
class SearchInterpretationCacheTest {

	private static final Duration TTL = Duration.ofMinutes(10);

	@Test
	@DisplayName("마지막으로 쓴 때부터 10분 안이면 다시 부르지 않고, 쓸 때마다 10분이 다시 시작된다")
	void slidingTenMinutes() {
		MovableClock clock = new MovableClock();
		SearchInterpretationCache<String> cache = new SearchInterpretationCache<>(clock, TTL, 1_000);
		AtomicInteger calls = new AtomicInteger();

		cache.get("반도체위주", () -> "v" + calls.incrementAndGet());
		clock.advance(Duration.ofMinutes(9).plusSeconds(59));
		cache.get("반도체위주", () -> "v" + calls.incrementAndGet());
		clock.advance(Duration.ofMinutes(9).plusSeconds(59));
		String reused = cache.get("반도체위주", () -> "v" + calls.incrementAndGet());

		assertThat(reused).isEqualTo("v1");
		assertThat(calls).hasValue(1);

		clock.advance(TTL);
		assertThat(cache.get("반도체위주", () -> "v" + calls.incrementAndGet())).isEqualTo("v2");
	}

	@Test
	@DisplayName("최대 개수를 넘으면 가장 오래 쓰지 않은 검색어부터 지운다")
	void evictsLeastRecentlyUsed() {
		SearchInterpretationCache<String> cache = new SearchInterpretationCache<>(new MovableClock(), TTL, 2);
		AtomicInteger calls = new AtomicInteger();
		cache.get("a", () -> "a" + calls.incrementAndGet());
		cache.get("b", () -> "b" + calls.incrementAndGet());
		cache.get("a", () -> "a" + calls.incrementAndGet());

		cache.get("c", () -> "c" + calls.incrementAndGet());

		assertThat(cache.get("a", () -> "again")).isEqualTo("a1");
		assertThat(cache.get("b", () -> "again")).isEqualTo("again");
	}

	@Test
	@DisplayName("같은 검색어의 해석이 진행 중이면 다른 요청은 다시 부르지 않고 그 결과를 기다린다")
	void concurrentRequestsShareOneLoad() throws Exception {
		MovableClock clock = new MovableClock();
		SearchInterpretationCache<String> cache = new SearchInterpretationCache<>(clock, TTL, 1_000);
		AtomicInteger calls = new AtomicInteger();
		CountDownLatch loading = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<String> first = pool.submit(() -> cache.get("배당반도체", () -> {
				calls.incrementAndGet();
				loading.countDown();
				await(release);
				return "해석";
			}));
			assertThat(loading.await(5, TimeUnit.SECONDS)).isTrue();
			int readsBefore = clock.reads();
			Future<String> second = pool.submit(() -> cache.get("배당반도체", () -> "다른 해석" + calls.incrementAndGet()));
			// 두 번째 요청이 캐시 잠금 안에서 시계를 읽으면 진행 중인 해석을 이미 잡은 것이다
			clock.awaitReads(readsBefore + 1);
			release.countDown();

			assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("해석");
			assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo("해석");
			assertThat(calls).hasValue(1);
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	@DisplayName("해석이 실패하면 캐시에 두지 않고 기다리던 요청도 같은 예외를 받는다. 다음 요청은 다시 부른다")
	void failureIsNotCached() {
		SearchInterpretationCache<String> cache = new SearchInterpretationCache<>(new MovableClock(), TTL, 1_000);

		assertThatThrownBy(() -> cache.get("q", () -> {
			throw new IllegalStateException("GMS 실패");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(cache.get("q", () -> "회복")).isEqualTo("회복");
	}

	@Test
	@DisplayName("해석 중 Error가 나도 기다리던 요청은 멈추지 않고 실패를 받는다")
	void waitersFailWhenLoaderThrowsError() throws Exception {
		MovableClock clock = new MovableClock();
		SearchInterpretationCache<String> cache = new SearchInterpretationCache<>(clock, TTL, 1_000);
		CountDownLatch loading = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<String> first = pool.submit(() -> cache.get("q", () -> {
				loading.countDown();
				await(release);
				throw new StackOverflowError("테스트");
			}));
			assertThat(loading.await(5, TimeUnit.SECONDS)).isTrue();
			int readsBefore = clock.reads();
			Future<String> second = pool.submit(() -> cache.get("q", () -> "다시 부르지 않는다"));
			clock.awaitReads(readsBefore + 1);
			release.countDown();

			assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(StackOverflowError.class);
			assertThatThrownBy(() -> second.get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
				.isNotInstanceOf(TimeoutException.class);
		} finally {
			pool.shutdownNow();
		}
	}

	/** 로더 안에서 신호를 기다린다. 5초 안에 오지 않으면 테스트가 실패하도록 예외를 던진다 */
	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(5, TimeUnit.SECONDS)) {
				throw new AssertionError("5초 안에 진행 신호를 받지 못했다");
			}
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new AssertionError("진행 신호를 기다리다 중단됐다", ex);
		}
	}

	private static final class MovableClock extends Clock {
		private Instant now = Instant.parse("2026-12-17T00:00:00Z");
		private final AtomicInteger reads = new AtomicInteger();

		int reads() {
			return reads.get();
		}

		/** 캐시는 잠금 안에서 시계를 읽는다. 읽은 횟수가 {@code count}가 될 때까지 기다린다 */
		void awaitReads(int count) throws InterruptedException {
			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
			while (reads.get() < count && System.nanoTime() < deadline) {
				Thread.sleep(5);
			}
			assertThat(reads.get()).isGreaterThanOrEqualTo(count);
		}

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			reads.incrementAndGet();
			return now;
		}
	}
}
