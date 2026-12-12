package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.DistributionFrequency;
import com.ssafy.etf.support.DbTest;

/** AI 추천 카드 후보·구성종목 조회 SQL을 실제 DB로 확인한다 (MVP-L06, Issue #175). */
@DbTest
class AiRecommendationCardMapperTest {
	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-10T00:00:00Z"));

	@Autowired
	private AiRecommendationCardMapper mapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("상장 ETF만 후보로 읽고 상장폐지 ETF는 읽지 않는다")
	void readsOnlyListedEtfs() {
		etf("E92001", "LISTED");
		etf("E92002", "DELISTED");

		assertThat(mapper.findCandidates()).extracting(AiRecommendationCardCandidate::ticker)
			.contains("E92001")
			.doesNotContain("E92002");
	}

	@Test
	@DisplayName("후보에 분류·위험 수준·총보수·순자산총액·가격 기준일·ETFro 마지막 성공 수집일을 담는다")
	void mapsCandidateColumns() {
		jdbc.update("INSERT INTO etf (ticker, name, asset_class, region, themes, is_market_representative, "
			+ "is_short_term_cash, yield_multiple, distribution_frequency, etfro_last_success_date, listing_status, "
			+ "created_at, updated_at) VALUES ('E92003', '테스트ETF', 'STOCK', 'US', JSON_ARRAY('AI·기술'), TRUE, "
			+ "FALSE, 1.00, 'MONTHLY', '2026-12-09', 'LISTED', ?, ?)", NOW, NOW);
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, net_assets, is_stale) "
			+ "VALUES ('E92003', '2026-12-10', 10000, 5000, FALSE)");
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES ('E92003', 0.050000)");
		jdbc.update(
			"INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date) VALUES ('E92003', 4, '2026-12-10')");

		AiRecommendationCardCandidate candidate = mapper.findCandidates()
			.stream()
			.filter(row -> row.ticker().equals("E92003"))
			.findFirst()
			.orElseThrow();

		assertThat(candidate.name()).isEqualTo("테스트ETF");
		assertThat(candidate.assetClass()).isEqualTo("STOCK");
		assertThat(candidate.region()).isEqualTo("US");
		assertThat(candidate.themes()).contains("AI·기술");
		assertThat(candidate.isMarketRepresentative()).isTrue();
		assertThat(candidate.isShortTermCash()).isFalse();
		assertThat(candidate.yieldMultiple()).isEqualByComparingTo("1");
		assertThat(candidate.distributionFrequency()).isEqualTo(DistributionFrequency.MONTHLY);
		assertThat(candidate.riskLevel()).isEqualTo(4);
		assertThat(candidate.totalFee()).isEqualByComparingTo("0.05");
		assertThat(candidate.netAssets()).isEqualTo(5000L);
		assertThat(candidate.priceBaseDate()).isEqualTo(LocalDate.parse("2026-12-10"));
		assertThat(candidate.etfroLastSuccessDate()).isEqualTo(LocalDate.parse("2026-12-09"));
		assertThat(candidate.cardDataBaseDate()).isEqualTo(LocalDate.parse("2026-12-09"));
	}

	@Test
	@DisplayName("값이 없는 후보는 0이나 빈 문자열이 아니라 null로 읽는다")
	void readsMissingAsNull() {
		etf("E92004", "LISTED");

		AiRecommendationCardCandidate candidate = mapper.findCandidates()
			.stream()
			.filter(row -> row.ticker().equals("E92004"))
			.findFirst()
			.orElseThrow();

		assertThat(candidate.riskLevel()).isNull();
		assertThat(candidate.totalFee()).isNull();
		assertThat(candidate.isShortTermCash()).isNull();
		assertThat(candidate.yieldMultiple()).isNull();
		assertThat(candidate.priceBaseDate()).isNull();
		assertThat(candidate.cardDataBaseDate()).isNull();
	}

	@Test
	@DisplayName("구성종목은 현금·파생을 빼고 순위대로, 한글명이 있으면 한글명으로 읽는다")
	void readsHoldingsWithoutCashOrDerivatives() {
		etf("E92005", "LISTED");
		etf("E92006", "LISTED");
		holding("E92005", 1, "CASH", null, true);
		holding("E92005", 2, "Alpha", "알파", false);
		holding("E92005", 3, "Beta", " ", false);
		holding("E92006", 1, "Gamma", null, false);

		List<AiRecommendationCardHolding> holdings = mapper.findHoldings(List.of("E92005", "E92006"));

		assertThat(holdings).containsExactly(new AiRecommendationCardHolding("E92005", "알파"),
			new AiRecommendationCardHolding("E92005", "Beta"), new AiRecommendationCardHolding("E92006", "Gamma"));
	}

	private void etf(String ticker, String status) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트 " + ticker, status, NOW, NOW);
	}

	private void holding(String ticker, int rank, String name, String nameKo, boolean cashOrDerivative) {
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, is_cash_or_derivative) "
			+ "VALUES (?, ?, ?, ?, ?)", ticker, rank, name, nameKo, cashOrDerivative);
	}
}
