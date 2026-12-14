package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;

/**
 * ETF 상세의 실제 DB 조회 (MVP-D01·D02, Issue #228).
 */
@DbTest
@Import({EtfDetailService.class, TradingCalendarService.class, EtfDetailFlowTest.FixedClock.class})
class EtfDetailFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-11T00:00:00Z"));

	@TestConfiguration
	static class FixedClock {
		@Bean
		Clock clock() {
			return Clock.fixed(Instant.parse("2026-12-11T05:00:00Z"), ZoneOffset.UTC);
		}
	}

	@Autowired
	private EtfDetailService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, '2026-12-10', ?) "
			+ "ON DUPLICATE KEY UPDATE published_base_date = '2026-12-10'", NOW);
	}

	@Test
	@DisplayName("공개 테이블의 기본 정보·종가·수익률을 읽는다")
	void readsPublishedTables() {
		etf("D31001");
		jdbc.update("UPDATE etf SET issuer = '테스트운용', index_name_etfro = 'ETFro지수', asset_class = 'STOCK', "
			+ "region = 'US', themes = JSON_ARRAY('반도체'), currency_hedged = true, listed_date = '2020-01-02', "
			+ "return_1y = 12, etfro_as_of = '2026-12-10', etfro_last_success_date = '2026-12-10' "
			+ "WHERE ticker = 'D31001'");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, trade_value, "
			+ "net_assets, is_stale) VALUES ('D31001', '2026-12-10', 10000, 1.5, 0, 500, false)");
		// 준비 테이블 값은 공개 전이라 읽지 않는다
		jdbc.update("INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES ('D31001', '공개전이름', 'LISTED', ?, ?)", NOW, NOW);

		EtfDetailResponse detail = service.get("D31001");

		assertThat(detail.name()).isEqualTo("테스트D31001");
		assertThat(detail.issuer()).isEqualTo("테스트운용");
		assertThat(detail.indexName()).isEqualTo("ETFro지수");
		assertThat(detail.themes()).containsExactly("반도체");
		assertThat(detail.currencyHedged()).isTrue();
		assertThat(detail.price().closePrice()).isEqualTo(10000L);
		assertThat(detail.price().changeRate()).isEqualByComparingTo("0.015");
		assertThat(detail.price().baseDate()).isEqualTo(LocalDate.parse("2026-12-10"));
		assertThat(detail.price().delayed()).isFalse();
		assertThat(detail.returns().oneYear()).isEqualByComparingTo("0.12");
		assertThat(detail.returns().delayed()).isFalse();
	}

	@Test
	@DisplayName("가격·수익률 값이 없으면 그 값만 null이고 나머지는 그대로 온다")
	void missingValuesAreNullOnly() {
		etf("D31002");

		EtfDetailResponse detail = service.get("D31002");

		assertThat(detail.name()).isEqualTo("테스트D31002");
		assertThat(detail.price().closePrice()).isNull();
		assertThat(detail.price().baseDate()).isNull();
		assertThat(detail.returns().oneYear()).isNull();
		assertThat(detail.returns().baseDate()).isNull();
		assertThat(detail.missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("대소문자가 다른 종목코드는 없는 ETF로 본다")
	void tickerIsCaseSensitive() {
		etf("D3100A");

		assertThat(service.get("D3100A").ticker()).isEqualTo("D3100A");
		assertThatThrownBy(() -> service.get("D3100a")).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(EtfErrorCode.ETF_NOT_FOUND));
	}

	@Test
	@DisplayName("지급 내역이 15건이면 지급기준일 최신순 12건을 지급기준일·실지급일·주당 분배금으로 읽는다 (MVP-D06)")
	void readsLatestTwelveDistributions() {
		etf("D32001");
		for (int month = 1; month <= 12; month++) {
			distribution("D32001", LocalDate.of(2025, month, 20), LocalDate.of(2025, month, 25), month * 10 + 0.5);
		}
		distribution("D32001", LocalDate.parse("2026-01-28"), null, 5);
		distribution("D32001", LocalDate.parse("2026-02-28"), LocalDate.parse("2026-03-03"), 6);
		distribution("D32001", LocalDate.parse("2026-03-28"), LocalDate.parse("2026-03-31"), 7);

		List<EtfDistributionPayment> payments = service.get("D32001").distributions().payments();

		assertThat(payments).hasSize(12);
		assertThat(payments).extracting(EtfDistributionPayment::recordDate).isSortedAccordingTo(
			java.util.Comparator.reverseOrder());
		assertThat(payments.get(0).recordDate()).isEqualTo(LocalDate.parse("2026-03-28"));
		assertThat(payments.get(0).payDate()).isEqualTo(LocalDate.parse("2026-03-31"));
		assertThat(payments.get(0).amountPerShare()).isEqualByComparingTo("7");
		assertThat(payments.get(1).payDate()).isEqualTo(LocalDate.parse("2026-03-03"));
		assertThat(payments.get(2).payDate()).isNull();
		assertThat(payments.get(3).amountPerShare()).isEqualByComparingTo("120.5");
		assertThat(payments.get(11).recordDate()).isEqualTo(LocalDate.parse("2025-04-20"));
	}

	@Test
	@DisplayName("지급 내역 행이 없으면 빈 목록이다 (MVP-D06)")
	void noDistributionRowsIsEmptyList() {
		etf("D32002");

		assertThat(service.get("D32002").distributions().payments()).isEmpty();
	}

	@Test
	@DisplayName("상장폐지 ETF는 DB에 지급 내역이 남아 있어도 빈 목록이다 (MVP-D01)")
	void delistedEtfHasNoDistributions() {
		etf("D32003");
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED', distribution_frequency = 'MONTHLY', "
			+ "etfro_as_of = '2026-11-30' WHERE ticker = 'D32003'");
		distribution("D32003", LocalDate.parse("2026-11-28"), LocalDate.parse("2026-11-30"), 10);

		EtfDetailDistributions distributions = service.get("D32003").distributions();

		assertThat(distributions.payments()).isEmpty();
		assertThat(distributions.frequency()).isNull();
		assertThat(distributions.baseDate()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL", "NONE", "UNDETERMINED"})
	@DisplayName("지급 주기는 etf.distribution_frequency 코드를 그대로 담는다 (MVP-D06)")
	void frequencyIsStoredCode(String code) {
		etf("D32004");
		jdbc.update("UPDATE etf SET distribution_frequency = ? WHERE ticker = 'D32004'", code);

		assertThat(service.get("D32004").distributions().frequency()).isEqualTo(code);
	}

	@Test
	@DisplayName("지급 주기 값이 없으면 null(정보 미확인)이다 (MVP-D06)")
	void missingFrequencyIsNull() {
		etf("D32005");

		assertThat(service.get("D32005").distributions().frequency()).isNull();
	}

	private void distribution(String ticker, LocalDate recordDate, LocalDate payDate, double amount) {
		jdbc.update("INSERT INTO etf_distribution (ticker, record_date, pay_date, amount_per_share, updated_at) "
			+ "VALUES (?, ?, ?, ?, ?)", ticker, recordDate, payDate, amount, NOW);
	}

	private void etf(String ticker) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, ?, 'LISTED', ?, ?)", ticker, "테스트" + ticker, NOW, NOW);
	}
}
