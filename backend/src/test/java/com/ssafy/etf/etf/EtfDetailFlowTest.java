package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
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
	@DisplayName("공개 테이블 etf_risk_level의 위험 수준·산출 방식·주간 수·계산 기준일과 etf의 추종 배수를 읽는다 (155주는 SHORT_HISTORY 그대로)")
	void readsRiskArea() {
		etf("D31003");
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker = 'D31003'");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, volatility, calc_base_date, method, weeks_used) "
			+ "VALUES ('D31003', 2, 0.2100, '2026-12-10', 'SHORT_HISTORY', 155)");
		// 준비 테이블 값은 공개 전이라 읽지 않는다
		jdbc.update("INSERT INTO etf_risk_level_staging (ticker, risk_level, calc_base_date, method, weeks_used) "
			+ "VALUES ('D31003', 6, '2026-12-11', 'STANDARD', 156)");

		EtfDetailRisk risk = service.get("D31003").risk();

		assertThat(risk.riskLevel()).isEqualTo(2);
		assertThat(risk.method()).isEqualTo("SHORT_HISTORY");
		assertThat(risk.weeksUsed()).isEqualTo(155);
		assertThat(risk.calcBaseDate()).isEqualTo(LocalDate.parse("2026-12-10"));
		assertThat(risk.yieldMultiple()).isEqualByComparingTo("2");
	}

	@Test
	@DisplayName("위험 수준 사유가 CHECKING이면 missingReasons.riskLevel에 담고, 빈 주간·분류 미확인 사유와 행이 없는 ETF는 키가 없다")
	void riskMissingReasonsFromTable() {
		etf("D31004");
		etf("D31005");
		etf("D31006");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date, missing_reason) "
			+ "VALUES ('D31004', NULL, '2026-12-10', 'CHECKING')");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date, missing_reason) "
			+ "VALUES ('D31005', NULL, '2026-12-10', 'MISSING_WEEK')");

		assertThat(service.get("D31004").missingReasons())
			.containsOnly(entry(EtfMissingKeys.RISK_LEVEL, MissingReason.CHECKING));
		assertThat(service.get("D31005").missingReasons()).doesNotContainKey(EtfMissingKeys.RISK_LEVEL);
		EtfDetailRisk noRow = service.get("D31006").risk();
		assertThat(noRow.riskLevel()).isNull();
		assertThat(noRow.calcBaseDate()).isNull();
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
	@DisplayName("etf_holding 12행이면 순위순으로 12행 모두 주고, 각 행에 순위·이름·비중(소수)·현금·파생 여부를 담는다")
	void holdingsAreAllTwelveRowsInRankOrder() {
		etf("D31003");
		jdbc.update("UPDATE etf SET holdings_as_of = '2026-12-04' WHERE ticker = 'D31003'");
		// 순위 역순으로 넣어도 순위순으로 읽는다. 3위는 현금 행이다
		for (int rank = 12; rank >= 1; rank--) {
			holding("D31003", rank, "한글" + rank, "Name" + rank, new BigDecimal(rank == 1 ? "12.5" : "1"), rank == 3);
		}

		EtfDetailHoldings holdings = service.get("D31003").holdings();

		assertThat(holdings.baseDate()).isEqualTo(LocalDate.parse("2026-12-04"));
		assertThat(holdings.items()).hasSize(12);
		assertThat(holdings.items()).extracting(EtfDetailHolding::rank)
			.containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
		assertThat(holdings.items().get(0).name()).isEqualTo("한글1");
		assertThat(holdings.items().get(0).weight()).isEqualByComparingTo("0.125");
		assertThat(holdings.items().get(0).cashOrDerivative()).isFalse();
		assertThat(holdings.items().get(2).cashOrDerivative()).isTrue();
		assertThat(holdings.items().get(11).weight()).isEqualByComparingTo("0.01");
	}

	@Test
	@DisplayName("구성종목 이름은 name_ko를 먼저 쓰고, 없으면 name, 둘 다 없으면 null이다")
	void holdingNamePrefersKoreanName() {
		etf("D31004");
		holding("D31004", 1, "한글이름", "EnglishName", new BigDecimal("1"), false);
		holding("D31004", 2, null, "EnglishName", new BigDecimal("1"), false);
		holding("D31004", 3, null, null, new BigDecimal("1"), false);

		List<EtfDetailHolding> items = service.get("D31004").holdings().items();

		assertThat(items).extracting(EtfDetailHolding::name).containsExactly("한글이름", "EnglishName", null);
	}

	@Test
	@DisplayName("구성종목의 비중이 없으면 null이고, 0은 0으로 구분한다")
	void holdingWeightIsNullWhenMissing() {
		etf("D31005");
		holding("D31005", 1, "한글1", null, null, true);
		holding("D31005", 2, "한글2", null, BigDecimal.ZERO, false);

		List<EtfDetailHolding> items = service.get("D31005").holdings().items();

		assertThat(items.get(0).weight()).isNull();
		assertThat(items.get(1).weight()).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("다른 ETF의 구성종목은 섞이지 않고, 구성종목 행이 없으면 빈 목록이다")
	void holdingsBelongToTheEtfOnly() {
		etf("D31006");
		etf("D31007");
		holding("D31007", 1, "한글1", null, new BigDecimal("1"), false);

		assertThat(service.get("D31006").holdings().items()).isEmpty();
		assertThat(service.get("D31007").holdings().items()).hasSize(1);
	}

	@Test
	@DisplayName("상장폐지 ETF는 구성종목 행이 있어도 빈 목록이다")
	void delistedEtfHasNoHoldings() {
		etf("D31008");
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'D31008'");
		holding("D31008", 1, "한글1", null, new BigDecimal("1"), false);

		assertThat(service.get("D31008").holdings().items()).isEmpty();
	}

	private void holding(String ticker, int rank, String nameKo, String name, BigDecimal weight, boolean cash) {
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, weight, is_cash_or_derivative) "
			+ "VALUES (?, ?, ?, ?, ?, ?)", ticker, rank, name, nameKo, weight, cash);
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

	@Test
	@DisplayName("공개 etf의 전체 종목 수·공개 범위와 현금·파생을 뺀 etf_holding 행 수로 일부 공개를 가리고, 준비 테이블 값은 읽지 않는다 (MVP-D03)")
	void partiallyDisclosedFromPublishedTables() {
		etf("D33001");
		etf("D33002");
		// 종목 10행과 현금·파생 2행: 전체 11개면 일부 공개, 전체 10개면 아니다
		jdbc.update("UPDATE etf SET holdings_count = 11, holdings_disclosure_policy = 'all' WHERE ticker = 'D33001'");
		jdbc.update("UPDATE etf SET holdings_count = 10, holdings_disclosure_policy = 'ALL' WHERE ticker = 'D33002'");
		for (String ticker : List.of("D33001", "D33002")) {
			for (int rank = 1; rank <= 12; rank++) {
				holding(ticker, rank, null, "Name" + rank, BigDecimal.ONE, rank > 10);
			}
		}
		jdbc.update(
			"INSERT INTO etf_staging (ticker, name, listing_status, holdings_count, holdings_disclosure_policy, "
				+ "created_at, updated_at) VALUES ('D33002', '공개전이름', 'LISTED', 99, 'top10', ?, ?)",
			NOW, NOW);

		assertThat(service.get("D33001").holdings().partiallyDisclosed()).isTrue();
		assertThat(service.get("D33002").holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("공개 etf.distribution_rate(퍼센트)를 최근 12개월 분배율(비율)로 읽고, 준비 테이블 값은 읽지 않는다 (MVP-D06)")
	void readsDistributionRate() {
		etf("D33003");
		etf("D33004");
		jdbc.update("UPDATE etf SET distribution_rate = 3.45 WHERE ticker = 'D33003'");
		jdbc.update("INSERT INTO etf_staging (ticker, name, listing_status, distribution_rate, created_at, updated_at) "
			+ "VALUES ('D33004', '공개전이름', 'LISTED', 9.99, ?, ?)", NOW, NOW);

		assertThat(service.get("D33003").distributions().rate()).isEqualByComparingTo("0.0345");
		assertThat(service.get("D33004").distributions().rate()).isNull();
	}

	@Test
	@DisplayName("공개 etf_risk_level의 계산 기간 시작·끝 날짜를 읽는다 (MVP-D05 보충)")
	void readsRiskCalcPeriod() {
		etf("D33005");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, volatility, calc_base_date, method, weeks_used, "
			+ "calc_period_start, calc_period_end) VALUES ('D33005', 3, 0.2100, '2026-12-10', 'SHORT_HISTORY', 100, "
			+ "'2025-01-03', '2026-12-04')");

		EtfDetailRisk risk = service.get("D33005").risk();

		assertThat(risk.calcPeriodStart()).isEqualTo(LocalDate.parse("2025-01-03"));
		assertThat(risk.calcPeriodEnd()).isEqualTo(LocalDate.parse("2026-12-04"));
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
