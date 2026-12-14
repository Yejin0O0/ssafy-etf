package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
	@DisplayName("공개 etf_fee의 총보수·합성총보수·거래비용과 보수 기준일을 읽고, 준비 테이블 값은 읽지 않는다")
	void readsPublishedFees() {
		etf("D31003");
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee, ter, trading_cost, as_of) "
			+ "VALUES ('D31003', 0.45, 0.52, 0.11, '2026-11-30')");
		jdbc.update("INSERT INTO etf_fee_staging (ticker, total_fee, ter, trading_cost, as_of) "
			+ "VALUES ('D31003', 0.99, 0.99, 0.99, '2026-12-10')");

		EtfDetailFees fees = service.get("D31003").fees();

		assertThat(fees.totalFee()).isEqualByComparingTo("0.0045");
		assertThat(fees.ter()).isEqualByComparingTo("0.0052");
		assertThat(fees.tradingCost()).isEqualByComparingTo("0.0011");
		assertThat(fees.baseDate()).isEqualTo(LocalDate.parse("2026-11-30"));
	}

	@Test
	@DisplayName("가격·수익률·비용 값이 없으면 그 값만 null이고 나머지는 그대로 온다")
	void missingValuesAreNullOnly() {
		etf("D31002");

		EtfDetailResponse detail = service.get("D31002");

		assertThat(detail.name()).isEqualTo("테스트D31002");
		assertThat(detail.price().closePrice()).isNull();
		assertThat(detail.price().baseDate()).isNull();
		assertThat(detail.returns().oneYear()).isNull();
		assertThat(detail.returns().baseDate()).isNull();
		// etf_fee 행이 없어도 상세는 조회된다
		assertThat(detail.fees().totalFee()).isNull();
		assertThat(detail.fees().baseDate()).isNull();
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

	private void etf(String ticker) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES (?, ?, 'LISTED', ?, ?)", ticker, "테스트" + ticker, NOW, NOW);
	}
}
