package com.ssafy.etf.interestetf;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.etf.EtfMissingKeys;
import com.ssafy.etf.etf.MissingReason;
import com.ssafy.etf.global.config.ClockConfig;
import com.ssafy.etf.support.DbTest;

/**
 * 관심 ETF 목록의 실제 DB 조회 (MVP-W03, Issue #46).
 */
@DbTest
@Import({InterestEtfService.class, ClockConfig.class})
class InterestEtfListFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));

	@Autowired
	private InterestEtfService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, '2026-12-07', ?)",
			NOW);
	}

	@Test
	@DisplayName("상장 ETF를 최근 찜한 순으로, 상장폐지 ETF를 그 뒤에 둔다. 시각이 같으면 종목코드순이다")
	void ordersListedThenDelisted() {
		long memberId = member("목록회원1");
		etf("D11001", "LISTED", null, null, null);
		etf("D11002", "LISTED", null, null, null);
		etf("D11003", "LISTED", null, null, null);
		etf("D11004", "DELISTED", null, null, null);
		etf("D11005", "DELISTED", null, null, null);
		interest(memberId, "D11001", "2026-12-08 01:00:00");
		interest(memberId, "D11003", "2026-12-08 02:00:00");
		interest(memberId, "D11002", "2026-12-08 02:00:00");
		interest(memberId, "D11004", "2026-12-08 04:00:00");
		interest(memberId, "D11005", "2026-12-08 03:00:00");

		assertThat(service.list(memberId).items()).extracting(InterestEtfListItem::ticker)
			.containsExactly("D11002", "D11003", "D11001", "D11004", "D11005");
	}

	@Test
	@DisplayName("레버리지·인버스·단기 자금용과 같은 지수 ETF를 모두 담고 다른 회원의 관심은 제외한다")
	void includesEveryOwnedType() {
		long memberId = member("목록회원2");
		long otherId = member("목록회원3");
		etf("D12001", "LISTED", "같은 지수", false, 2);
		etf("D12002", "LISTED", "같은 지수", false, -1);
		etf("D12003", "LISTED", "다른 지수", true, 1);
		etf("D12004", "LISTED", "같은 지수", false, 1);
		etf("D12005", "LISTED", null, false, 1);
		for (String ticker : new String[] {"D12001", "D12002", "D12003", "D12004"}) {
			interest(memberId, ticker, "2026-12-08 01:00:00");
		}
		interest(otherId, "D12005", "2026-12-08 02:00:00");

		assertThat(service.list(memberId).items()).extracting(InterestEtfListItem::ticker)
			.containsExactly("D12001", "D12002", "D12003", "D12004");
	}

	@Test
	@DisplayName("목록 행 값·찜 시각·상장폐지 여부와 공개 기준일을 반환하고 없는 시세는 null이다")
	void returnsRowsAndBaseDate() {
		long memberId = member("목록회원4");
		etf("D13001", "LISTED", null, false, 2);
		etf("D13002", "DELISTED", null, false, 1);
		interest(memberId, "D13001", "2026-12-08 01:00:00");
		interest(memberId, "D13002", "2026-12-08 02:00:00");
		jdbc.update("UPDATE etf SET asset_class = 'STOCK', region = 'US' WHERE ticker = 'D13001'");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) "
			+ "VALUES ('D13001', '2026-12-07', 12345, 1.25, 100000, 500000000, false)");
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES ('D13001', 0.15)");
		jdbc.update(
			"INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date) VALUES ('D13001', 4, '2026-12-07')");

		InterestEtfListResponse response = service.list(memberId);
		InterestEtfListItem listed = response.items().getFirst();
		InterestEtfListItem delisted = response.items().get(1);

		assertThat(response.baseDate()).isEqualTo(LocalDate.parse("2026-12-07"));
		assertThat(listed.ticker()).isEqualTo("D13001");
		assertThat(listed.name()).isEqualTo("테스트D13001");
		assertThat(listed.assetClass()).isEqualTo("STOCK");
		assertThat(listed.region()).isEqualTo("US");
		assertThat(listed.riskLevel()).isEqualTo(4);
		assertThat(listed.totalFee()).isEqualByComparingTo("0.0015");
		assertThat(listed.netAssets()).isEqualTo(500000000L);
		assertThat(listed.closePrice()).isEqualTo(12345L);
		assertThat(listed.changeRate()).isEqualByComparingTo("0.0125");
		assertThat(listed.addedAt().toString()).isEqualTo("2026-12-08T10:00+09:00");
		assertThat(listed.delisted()).isFalse();
		assertThat(listed.missingReasons()).isEmpty();
		assertThat(delisted.delisted()).isTrue();
		assertThat(delisted.closePrice()).isNull();
		assertThat(delisted.changeRate()).isNull();
	}

	@Test
	@DisplayName("관심 ETF가 없으면 기준일과 빈 items 배열을 반환한다")
	void returnsEmptyItems() {
		InterestEtfListResponse response = service.list(member("목록회원5"));
		assertThat(response.baseDate()).isEqualTo(LocalDate.parse("2026-12-07"));
		assertThat(response.items()).isEmpty();
	}

	@Test
	@DisplayName("목록은 페이지 구분 없이 최대 30개를 반환한다")
	void limitsToThirty() {
		long memberId = member("목록회원6");
		for (int number = 1; number <= 31; number++) {
			String ticker = "D" + String.format("%05d", number + 14000);
			etf(ticker, "LISTED", null, false, 1);
			interest(memberId, ticker, "2026-12-08 01:00:00");
		}

		assertThat(service.list(memberId).items()).hasSize(30);
		assertThat(service.list(memberId).items().getFirst().ticker()).isEqualTo("D14001");
	}

	@Test
	@DisplayName("위험 수준이 비고 사유가 CHECKING인 행은 missingReasons.riskLevel=CHECKING을 담는다")
	void riskLevelCheckingFillsMissingReason() {
		long memberId = member("목록회원7");
		etf("D15001", "LISTED", null, false, 1);
		interest(memberId, "D15001", "2026-12-08 01:00:00");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, missing_reason, calc_base_date) "
			+ "VALUES ('D15001', NULL, 'CHECKING', '2026-12-07')");

		InterestEtfListItem item = service.list(memberId).items().getFirst();

		assertThat(item.riskLevel()).isNull();
		assertThat(item.missingReasons()).containsExactly(Map.entry(EtfMissingKeys.RISK_LEVEL, MissingReason.CHECKING));
	}

	@Test
	@DisplayName("종가 미갱신 행은 stale=true, 종가·순자산을 유지하고 등락률은 null이다")
	void staleRowKeepsPriceAndClearsChangeRate() {
		long memberId = member("목록회원8");
		etf("D16001", "LISTED", null, false, 1);
		interest(memberId, "D16001", "2026-12-08 01:00:00");
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) "
			+ "VALUES ('D16001', '2026-12-05', 10234, NULL, 0, 700000000, true)");

		InterestEtfListItem item = service.list(memberId).items().getFirst();

		assertThat(item.stale()).isTrue();
		assertThat(item.closePrice()).isEqualTo(10234L);
		assertThat(item.netAssets()).isEqualTo(700000000L);
		assertThat(item.changeRate()).isNull();
	}

	@Test
	@DisplayName("공개 기준일이 아직 없으면 baseDate는 null이다")
	void baseDateIsNullBeforePublish() {
		jdbc.update("DELETE FROM publish_state WHERE id = 1");
		long memberId = member("목록회원9");

		InterestEtfListResponse response = service.list(memberId);

		assertThat(response.baseDate()).isNull();
		assertThat(response.items()).isEmpty();
	}

	private long member(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, NOW, NOW, NOW);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void etf(String ticker, String status, String indexName, Boolean shortTerm, Integer multiple) {
		jdbc.update("INSERT INTO etf (ticker, name, index_name_krx, is_short_term_cash, yield_multiple, "
			+ "listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
			ticker, "테스트" + ticker, indexName, shortTerm, multiple, status, NOW, NOW);
	}

	private void interest(long memberId, String ticker, String addedAt) {
		jdbc.update("INSERT INTO interest_etf (member_id, etf_ticker, created_at) VALUES (?, ?, ?)",
			memberId, ticker, Timestamp.valueOf(addedAt));
	}
}
