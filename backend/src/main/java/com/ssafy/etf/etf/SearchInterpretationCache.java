package com.ssafy.etf.etf;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * 정규화한 검색어별 자연어 검색 해석 캐시 (MVP-L10 보충, ADR 0036). 마지막으로 쓴 때부터 {@code ttl} 동안 두고, {@code maxSize}를 넘으면
 * 가장 오래 쓰지 않은 것부터 지운다. 같은 검색어의 해석이 진행 중이면 다른 요청은 다시 부르지 않고 그 결과를 기다린다. 실패는 두지 않는다.
 * 서버 메모리에만 두고 DB와 로그에 남기지 않는다.
 */
final class SearchInterpretationCache<V> {

	private final Clock clock;
	private final Duration ttl;
	private final Map<String, Cached<V>> entries;
	private final Map<String, CompletableFuture<V>> loading = new HashMap<>();

	SearchInterpretationCache(Clock clock, Duration ttl, int maxSize) {
		this.clock = clock;
		this.ttl = ttl;
		this.entries = new LinkedHashMap<>(16, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, Cached<V>> eldest) {
				return size() > maxSize;
			}
		};
	}

	/**
	 * 캐시에 있으면 그 값을, 없으면 {@code loader}로 만든 값을 돌려준다.
	 *
	 * @throws RuntimeException {@code loader}가 던진 예외. 기다리던 요청도 같은 예외를 받는다
	 */
	V get(String key, Supplier<V> loader) {
		CompletableFuture<V> future;
		boolean owner = false;
		synchronized (this) {
			Instant now = clock.instant();
			removeExpired(now);
			Cached<V> entry = entries.get(key);
			if (entry != null) {
				entry.lastUsed = now;
				return entry.value;
			}
			future = loading.get(key);
			if (future == null) {
				future = new CompletableFuture<>();
				loading.put(key, future);
				owner = true;
			}
		}
		if (!owner) {
			return join(future);
		}
		try {
			V value = loader.get();
			synchronized (this) {
				entries.put(key, new Cached<>(value, clock.instant()));
			}
			future.complete(value);
			return value;
		} catch (RuntimeException | Error ex) {
			// Error도 알리지 않으면 기다리던 요청이 끝없이 멈춘다
			future.completeExceptionally(ex);
			throw ex;
		} finally {
			synchronized (this) {
				loading.remove(key);
			}
		}
	}

	private void removeExpired(Instant now) {
		Iterator<Cached<V>> iterator = entries.values().iterator();
		while (iterator.hasNext()) {
			if (!iterator.next().lastUsed.plus(ttl).isAfter(now)) {
				iterator.remove();
			}
		}
	}

	private static <V> V join(CompletableFuture<V> future) {
		try {
			return future.join();
		} catch (CompletionException ex) {
			if (ex.getCause() instanceof RuntimeException cause) {
				throw cause;
			}
			throw ex;
		}
	}

	private static final class Cached<V> {
		private final V value;
		private Instant lastUsed;

		Cached(V value, Instant lastUsed) {
			this.value = value;
			this.lastUsed = lastUsed;
		}
	}
}
