package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.support.MutableClock;

/**
 * 요청자 IP마다 지표 이벤트 쓰기를 제한한다 (MVP-T11 보충, Issue #166).
 */
class RiskProfileEventWriteLimiterTest {

	private static final String IP = "203.0.113.10";
	private static final String OTHER_IP = "203.0.113.20";

	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T00:00:00Z"));
	private final RiskProfileEventWriteLimiter limiter = new RiskProfileEventWriteLimiter(clock, 60);

	@Test
	@DisplayName("같은 요청자 IP는 1분에 60건까지 받고 61번째부터는 거절한다")
	void rejectsOverLimitInOneMinute() {
		IntStream.range(0, 60).forEach(i -> assertThat(limiter.tryAcquire(IP, shareClick())).isTrue());

		assertThat(limiter.tryAcquire(IP, shareClick())).isFalse();
		clock.advance(Duration.ofSeconds(59));
		assertThat(limiter.tryAcquire(IP, shareClick())).isFalse();
	}

	@Test
	@DisplayName("1분이 지나면 같은 IP가 다시 기록할 수 있다")
	void allowsAgainAfterOneMinute() {
		IntStream.range(0, 61).forEach(i -> limiter.tryAcquire(IP, shareClick()));

		clock.advance(Duration.ofMinutes(1));

		assertThat(limiter.tryAcquire(IP, shareClick())).isTrue();
	}

	@Test
	@DisplayName("다른 IP의 요청은 따로 센다")
	void countsEachIpSeparately() {
		IntStream.range(0, 61).forEach(i -> limiter.tryAcquire(IP, shareClick()));

		assertThat(limiter.tryAcquire(OTHER_IP, shareClick())).isTrue();
	}

	@Test
	@DisplayName("같은 IP가 같은 유입 채널로 보낸 공유 화면 조회는 10초 안에 다시 오면 무시한다")
	void ignoresRepeatedShareViewWithin10Seconds() {
		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView("share"))).isTrue();
		clock.advance(Duration.ofSeconds(9));

		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView("share"))).isFalse();
	}

	@Test
	@DisplayName("공유 화면 조회는 10초가 지났거나 유입 채널이나 IP가 다르면 남긴다")
	void allowsShareViewAfter10SecondsOrOtherChannel() {
		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView("share"))).isTrue();

		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView("copy"))).isTrue();
		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView(null))).isTrue();
		assertThat(limiter.tryAcquire(OTHER_IP, RiskProfileEvent.shareView("share"))).isTrue();
		clock.advance(Duration.ofSeconds(10));
		assertThat(limiter.tryAcquire(IP, RiskProfileEvent.shareView("share"))).isTrue();
	}

	@Test
	@DisplayName("지난 기록은 정리돼 오래 쓰여도 요청자 IP마다 쌓이지 않는다")
	void forgetsExpiredEntries() {
		IntStream.range(0, 100).forEach(i -> limiter.tryAcquire("198.51.100." + i, RiskProfileEvent.shareView(null)));

		clock.advance(Duration.ofMinutes(1));
		limiter.tryAcquire(IP, shareClick());

		assertThat(limiter.trackedKeys()).isEqualTo(1);
	}

	@Test
	@DisplayName("한도를 1보다 작게 설정하면 서버가 뜨지 않는다(모든 이벤트를 몰래 버리지 않게)")
	void rejectsLimitBelowOne() {
		assertThatIllegalArgumentException().isThrownBy(() -> new RiskProfileEventWriteLimiter(clock, 0));
	}

	private static RiskProfileEvent shareClick() {
		return RiskProfileEvent.shareClick("share");
	}
}
