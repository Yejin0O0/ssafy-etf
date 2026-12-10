package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 일반 목록의 실제 DB 조회 (MVP-L01·L02·L08, ADR 0013, Issue #60·#81).
 */
@DbTest
@Import(EtfListService.class)
class EtfListFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));

	@Autowired
	private EtfListService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		// 로컬 DB에 더미 ETF가 있어도 이 테스트의 ETF만 목록에 남게 한다. 테스트가 끝나면 롤백된다
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED'");
		jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, '2026-12-07', ?) "
			+ "ON DUPLICATE KEY UPDATE published_base_date = '2026-12-07'", NOW);
	}

	@Test
	@DisplayName("순자산총액 내림차순이고 같은 값끼리는 종목코드순, 순자산총액이 비면 맨 아래에 종목코드순이다")
	void ordersByNetAssetsThenTicker() {
		listed("D21005", 300L);
		listed("D21003", 500L);
		listed("D21004", 300L);
		listed("D21002", 300L);
		listed("D21007", null);
		listed("D21006", null);
		etf("D21001", "LISTED");

		assertThat(service.list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null).items()).extracting(EtfListItem::ticker)
			.containsExactly("D21003", "D21002", "D21004", "D21005", "D21001", "D21006", "D21007");
	}

	@Test
	@DisplayName("page·size로 조회하면 OFFSET = page × size 범위의 항목이 오고, 범위를 넘으면 빈 items다")
	void returnsRowsInOffsetRange() {
		for (int number = 1; number <= 7; number++) {
			listed("D2200" + number, 1000L - number);
		}

		assertThat(service.list(null, EtfListSort.NET_ASSETS_DESC, 1, 3, null).items()).extracting(EtfListItem::ticker)
			.containsExactly("D22004", "D22005", "D22006");
		assertThat(service.list(null, EtfListSort.NET_ASSETS_DESC, 2, 3, null).items()).extracting(EtfListItem::ticker)
			.containsExactly("D22007");
		assertThat(service.list(null, EtfListSort.NET_ASSETS_DESC, 3, 3, null).items()).isEmpty();
	}

	@Test
	@DisplayName("상장폐지 ETF는 목록과 totalCount에서 빠지고, 레버리지·인버스·단기 자금용 ETF는 남는다")
	void excludesDelistedOnly() {
		listed("D23001", 100L);
		listed("D23002", 200L);
		listed("D23003", 300L);
		listed("D23004", 900L);
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'D23004'");
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker = 'D23001'");
		jdbc.update("UPDATE etf SET yield_multiple = -1 WHERE ticker = 'D23002'");
		jdbc.update("UPDATE etf SET is_short_term_cash = true WHERE ticker = 'D23003'");

		EtfListResponse response = service.list(null, EtfListSort.NET_ASSETS_DESC, 0, 2, null);

		assertThat(response.page().totalCount()).isEqualTo(3L);
		assertThat(response.page().hasNext()).isTrue();
		assertThat(response.items()).extracting(EtfListItem::ticker).containsExactly("D23003", "D23002");
	}

	@Test
	@DisplayName("행 값과 공개 기준일을 반환한다. 비율은 소수이고, 종가 미갱신 행은 등락률·거래대금이 null이다")
	void returnsRowValuesAndBaseDate() {
		etf("D24001", "LISTED");
		etf("D24002", "LISTED");
		jdbc.update("UPDATE etf SET asset_class = 'STOCK', region = 'US', yield_multiple = 1, "
			+ "is_short_term_cash = false WHERE ticker = 'D24001'");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) "
			+ "VALUES ('D24001', '2026-12-07', 12345, 1.25, 100000, 500000000, false)");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) "
			+ "VALUES ('D24002', '2026-12-05', 10234, NULL, NULL, 400000000, true)");
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES ('D24001', 0.15)");
		jdbc.update(
			"INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date) VALUES ('D24001', 4, '2026-12-07')");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, missing_reason, calc_base_date) "
			+ "VALUES ('D24002', NULL, 'CHECKING', '2026-12-07')");

		EtfListResponse response = service.list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null);
		EtfListItem fresh = response.items().getFirst();
		EtfListItem stale = response.items().get(1);

		assertThat(response.baseDate()).isEqualTo(LocalDate.parse("2026-12-07"));
		assertThat(fresh.ticker()).isEqualTo("D24001");
		assertThat(fresh.name()).isEqualTo("테스트D24001");
		assertThat(fresh.assetClass()).isEqualTo("STOCK");
		assertThat(fresh.region()).isEqualTo("US");
		assertThat(fresh.yieldMultiple()).isEqualByComparingTo("1");
		assertThat(fresh.shortTermCash()).isFalse();
		assertThat(fresh.riskLevel()).isEqualTo(4);
		assertThat(fresh.totalFee()).isEqualByComparingTo("0.0015");
		assertThat(fresh.netAssets()).isEqualTo(500000000L);
		assertThat(fresh.closePrice()).isEqualTo(12345L);
		assertThat(fresh.changeRate()).isEqualByComparingTo("0.0125");
		assertThat(fresh.tradeValue()).isEqualTo(100000L);
		assertThat(fresh.stale()).isFalse();
		assertThat(fresh.missingReasons()).isEmpty();
		assertThat(stale.stale()).isTrue();
		assertThat(stale.closePrice()).isEqualTo(10234L);
		assertThat(stale.changeRate()).isNull();
		assertThat(stale.tradeValue()).isNull();
		assertThat(stale.riskLevel()).isNull();
		assertThat(stale.missingReasons())
			.containsExactly(Map.entry(EtfMissingKeys.RISK_LEVEL, MissingReason.CHECKING));
	}

	@Test
	@DisplayName("총보수 낮은 순은 총보수 오름차순이고 같은 값끼리는 종목코드순, 총보수가 비면 맨 아래에 종목코드순이다")
	void ordersByTotalFeeAscending() {
		priced("D25004", "0.50", null, null);
		priced("D25003", "0.10", null, null);
		priced("D25001", "0.10", null, null);
		priced("D25006", null, null, null);
		priced("D25002", "0.30", null, null);
		etf("D25005", "LISTED");

		assertThat(tickers(EtfListSort.TOTAL_FEE_ASC))
			.containsExactly("D25001", "D25003", "D25002", "D25004", "D25005", "D25006");
	}

	@Test
	@DisplayName("등락률 높은 순은 등락률 내림차순이고 같은 값끼리는 종목코드순, 등락률이 빈 종가 미갱신 ETF는 맨 아래다")
	void ordersByChangeRateDescending() {
		priced("D26001", null, "-2.5", null);
		priced("D26005", null, "3.1", null);
		priced("D26003", null, "0", null);
		priced("D26002", null, "3.1", null);
		priced("D26004", null, null, null);
		jdbc.update("UPDATE etf_current_price SET is_stale = true WHERE ticker = 'D26004'");

		assertThat(tickers(EtfListSort.CHANGE_RATE_DESC))
			.containsExactly("D26002", "D26005", "D26003", "D26001", "D26004");
	}

	@Test
	@DisplayName("거래대금순은 거래대금 내림차순이고 같은 값끼리는 종목코드순, 거래대금이 적어도 빠지지 않고 비면 맨 아래다")
	void ordersByTradeValueDescending() {
		priced("D27003", null, null, 0L);
		priced("D27001", null, null, 900L);
		priced("D27004", null, null, 900L);
		priced("D27002", null, null, null);
		priced("D27005", null, null, 5L);

		assertThat(tickers(EtfListSort.TRADE_VALUE_DESC))
			.containsExactly("D27001", "D27004", "D27005", "D27003", "D27002");
	}

	@Test
	@DisplayName("종가 미갱신 ETF는 등락률·거래대금이 저장돼 있어도 비운 값으로 보고 두 정렬에서 맨 아래에 종목코드순이다")
	void ordersStaleEtfsLastByChangeRateAndTradeValue() {
		priced("D29001", null, "0.5", 900L);
		priced("D29002", null, "8.8", 4000L);
		priced("D29003", null, "-1.0", 100L);
		priced("D29004", null, "9.9", 5000L);
		jdbc.update("UPDATE etf_current_price SET is_stale = true WHERE ticker IN ('D29002', 'D29004')");

		assertThat(tickers(EtfListSort.CHANGE_RATE_DESC)).containsExactly("D29001", "D29003", "D29002", "D29004");
		assertThat(tickers(EtfListSort.TRADE_VALUE_DESC)).containsExactly("D29001", "D29003", "D29002", "D29004");
	}

	@ParameterizedTest
	@EnumSource(EtfListSort.class)
	@DisplayName("어떤 정렬에서도 레버리지·인버스·단기 자금용·같은 기초지수 ETF를 빼거나 묶지 않는다")
	void keepsEveryListedEtfInEverySort(EtfListSort sort) {
		priced("D28001", "0.10", "1.0", 100L);
		priced("D28002", "0.20", "2.0", 200L);
		priced("D28003", "0.30", "3.0", 300L);
		priced("D28004", "0.40", "4.0", 400L);
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker = 'D28001'");
		jdbc.update("UPDATE etf SET yield_multiple = -1 WHERE ticker = 'D28002'");
		jdbc.update("UPDATE etf SET is_short_term_cash = true WHERE ticker = 'D28003'");
		jdbc.update("UPDATE etf SET index_name_krx = '테스트지수' WHERE ticker IN ('D28003', 'D28004')");

		EtfListResponse response = service.list(null, sort, 0, 20, null);

		assertThat(response.page().totalCount()).isEqualTo(4L);
		assertThat(response.items()).extracting(EtfListItem::ticker)
			.containsExactlyInAnyOrder("D28001", "D28002", "D28003", "D28004");
	}

	private void listed(String ticker, Long netAssets) {
		etf(ticker, "LISTED");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES (?, '2026-12-07', 10000, 0, 0, ?, false)", ticker, netAssets);
	}

	private void priced(String ticker, String totalFee, String changeRate, Long tradeValue) {
		etf(ticker, "LISTED");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES (?, '2026-12-07', 10000, ?, ?, 1000, false)", ticker,
			changeRate == null ? null : new BigDecimal(changeRate), tradeValue);
		if (totalFee != null) {
			jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES (?, ?)", ticker, new BigDecimal(totalFee));
		}
	}

	private List<String> tickers(EtfListSort sort) {
		return service.list(null, sort, 0, 20, null).items().stream().map(EtfListItem::ticker).toList();
	}

	private void etf(String ticker, String status) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트" + ticker, status, NOW, NOW);
	}
}
