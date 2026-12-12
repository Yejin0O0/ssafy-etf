package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileConversionResponse;
import com.ssafy.etf.support.DbTest;

/**
 * 완료율·공유 전환율 계산을 실제 테이블로 확인한다 (MVP-T11 보충, Issue #150).
 */
@DbTest
@Import({RiskProfileMetricsService.class, RiskProfileMetricsFlowTest.Config.class})
class RiskProfileMetricsFlowTest {

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
	private static final LocalDate TO = LocalDate.of(2026, 12, 10);
	/** 기간 첫 순간: 12월 1일 0시(한국 시간) */
	private static final Instant FIRST = Instant.parse("2026-11-30T15:00:00Z");
	/** 기간 마지막 순간 근처: 12월 10일 23시 59분(한국 시간) */
	private static final Instant LAST = Instant.parse("2026-12-10T14:59:00Z");
	/** 지금: 12월 11일 9시(한국 시간). 보관 기간(90일)은 9월 12일 9시(한국 시간)부터다 */
	private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

	@Autowired
	private RiskProfileMetricsService riskProfileMetricsService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;
	private int attempts;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("완료율은 기간 안(한국 날짜, 양끝 포함)의 결과 도달 ÷ 시작이다")
	void completionRate() {
		for (int i = 0; i < 4; i++) {
			start("home", null, i == 0 ? FIRST : LAST);
		}
		event("result_reached", null, null, FIRST);
		event("result_reached", null, null, FIRST);
		event("result_reached", null, null, LAST);
		start("home", null, FIRST.minusSeconds(1));
		event("result_reached", null, null, LAST.plusSeconds(60));

		RiskProfileMetricsResponse metrics = riskProfileMetricsService.calculate(FROM, TO);

		assertThat(metrics.completion().startCount()).isEqualTo(4);
		assertThat(metrics.completion().reachedCount()).isEqualTo(3);
		assertThat(metrics.completion().rate()).isEqualTo(new BigDecimal("0.7500"));
	}

	@Test
	@DisplayName("공유 전환율은 공유 화면에서 온 시작 ÷ 공유 화면 조회를 전체·share·copy로 계산하고, 유입 채널 없는 조회와 시작은 전체에만 든다")
	void shareConversionRate() {
		for (int i = 0; i < 2; i++) {
			event("share_view", null, "share", FIRST);
		}
		for (int i = 0; i < 4; i++) {
			event("share_view", null, "copy", FIRST);
		}
		event("share_view", null, null, FIRST);
		event("share_view", null, null, FIRST);
		start("share", "share", LAST);
		start("share", "copy", LAST);
		start("share", null, LAST);
		start("home", null, LAST);
		event("share_click", null, null, LAST);

		RiskProfileMetricsResponse.RiskProfileShareConversionResponse conversion = riskProfileMetricsService
			.calculate(FROM, TO)
			.shareConversion();

		assertThat(conversion.all()).isEqualTo(new RiskProfileConversionResponse(8, 3, new BigDecimal("0.3750")));
		assertThat(conversion.share()).isEqualTo(new RiskProfileConversionResponse(2, 1, new BigDecimal("0.5000")));
		assertThat(conversion.copy()).isEqualTo(new RiskProfileConversionResponse(4, 1, new BigDecimal("0.2500")));
	}

	@Test
	@DisplayName("분모가 0이면 비율은 0이 아니라 집계 불가(null)다")
	void zeroDenominator() {
		event("share_view", null, "share", FIRST);

		RiskProfileMetricsResponse metrics = riskProfileMetricsService.calculate(FROM, TO);

		assertThat(metrics.completion().startCount()).isZero();
		assertThat(metrics.completion().rate()).isNull();
		assertThat(metrics.shareConversion().share())
			.isEqualTo(new RiskProfileConversionResponse(1, 0, new BigDecimal("0.0000")));
		assertThat(metrics.shareConversion().copy()).isEqualTo(new RiskProfileConversionResponse(0, 0, null));
	}

	@Test
	@DisplayName("비율은 소수 넷째 자리에서 반올림한다(0.6667 = 66.67%)")
	void roundsRate() {
		for (int i = 0; i < 3; i++) {
			start("home", null, FIRST);
		}
		event("result_reached", null, null, FIRST);
		event("result_reached", null, null, FIRST);

		assertThat(riskProfileMetricsService.calculate(FROM, TO).completion().rate())
			.isEqualTo(new BigDecimal("0.6667"));
	}

	@Test
	@DisplayName("시작일이 종료일보다 늦으면 INVALID_INPUT이다")
	void rejectsReversedPeriod() {
		assertThatThrownBy(() -> riskProfileMetricsService.calculate(TO, FROM))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
	}

	private void start(String entryPath, String channel, Instant at) {
		attempts++;
		jdbc.update("INSERT INTO event_log (event_type, attempt_id, entry_path, ref, created_at) "
			+ "VALUES ('test_start', ?, ?, ?, ?)", "attempt-" + attempts, entryPath, channel, utc(at));
	}

	private void event(String eventType, String entryPath, String channel, Instant at) {
		jdbc.update("INSERT INTO event_log (event_type, entry_path, ref, created_at) VALUES (?, ?, ?, ?)", eventType,
			entryPath, channel, utc(at));
	}

	/** 앱은 시각을 UTC로 넣는다(RiskProfileEventService) */
	private static LocalDateTime utc(Instant at) {
		return LocalDateTime.ofInstant(at, ZoneOffset.UTC);
	}

	@Test
	@DisplayName("보관 기간(90일) 안에서 시작하는 기간은 계산한다")
	void calculatesWithinRetention() {
		LocalDate from = LocalDate.of(2026, 9, 13);

		assertThat(riskProfileMetricsService.calculate(from, TO).from()).isEqualTo(from);
	}

	@Test
	@DisplayName("시작일 0시가 보관 기간(90일)보다 앞서면 지워진 이벤트가 있을 수 있어 INVALID_INPUT이다")
	void rejectsPeriodBeyondRetention() {
		assertThatThrownBy(() -> riskProfileMetricsService.calculate(LocalDate.of(2026, 9, 12), TO))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}
}
