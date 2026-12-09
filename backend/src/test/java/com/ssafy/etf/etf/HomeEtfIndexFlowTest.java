package com.ssafy.etf.etf;

import static com.ssafy.etf.etf.HomeIndex.*;
import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 홈 INDEX 선정 조건과 대표 ETF를 실제 DB로 확인한다 (MVP-H02, ADR 0034, docs/data/home-index.md).
 */
@DbTest
@Import({HomeEtfIndexService.class, HomeEtfIndexFlowTest.FixedClock.class})
class HomeEtfIndexFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClock {

		/** 2026-12-08 KST. 세트: 커버드콜 → 리츠 → 국내 대표지수 → 미국 대표지수 → 반도체 → AI·기술 */
		@Bean
		Clock clock() {
			return Clock.fixed(Instant.parse("2026-12-08T03:00:00Z"), ZoneOffset.UTC);
		}
	}

	@Autowired
	private HomeEtfIndexService service;
	@Autowired
	private HomeEtfIndexMapper mapper;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private SqlSessionTemplate sqlSession;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		// 로컬 DB에 더미 ETF가 있어도 이 테스트의 ETF만 후보로 남게 한다. 테스트가 끝나면 롤백된다
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED'");
	}

	@Test
	@DisplayName("국내 대표지수: 시장대표이고 지역이 국내인 ETF")
	void domesticMarket() {
		etf("H10001", "KODEX 200", 900L, "is_market_representative = true, region = 'DOMESTIC'");
		etf("H10002", "TIGER 미국S&P500", 950L, "is_market_representative = true, region = 'US'");
		etf("H10003", "KODEX 반도체", 990L, "is_market_representative = false, region = 'DOMESTIC'");

		assertThat(tickers(DOMESTIC_MARKET)).containsExactly("H10001");
	}

	@Test
	@DisplayName("미국 대표지수: 지역이 미국이고 상품명에 S&P500이나 나스닥100이 있는 ETF")
	void usMarket() {
		etf("H11001", "TIGER 미국S&P500", 900L, "region = 'US'");
		etf("H11002", "KODEX 미국나스닥100", 800L, "region = 'US'");
		etf("H11003", "TIGER 미국배당다우존스", 990L, "region = 'US'");
		etf("H11004", "KODEX S&P500 국내상장", 995L, "region = 'DOMESTIC'");

		assertThat(tickers(US_MARKET)).containsExactly("H11001", "H11002");
	}

	@Test
	@DisplayName("반도체·AI·기술·2차전지: themes 배열에 그 테마 이름이 있는 ETF")
	void themes() {
		etf("H12001", "반도체A", 900L, "themes = JSON_ARRAY('반도체')");
		etf("H12002", "AI A", 800L, "themes = JSON_ARRAY('AI·기술', '반도체')");
		etf("H12003", "배터리A", 700L, "themes = JSON_ARRAY('2차전지')");
		etf("H12004", "테마없음", 990L, "themes = JSON_ARRAY()");

		assertThat(tickers(SEMICONDUCTOR)).containsExactly("H12001", "H12002");
		assertThat(tickers(AI_TECH)).containsExactly("H12002");
		assertThat(tickers(SECONDARY_BATTERY)).containsExactly("H12003");
	}

	@Test
	@DisplayName("국내 채권: 국내이고 자산 경로가 '채권 > 국공채'로 시작하며 단기 자금용이 아닌 ETF")
	void domesticBond() {
		etf("H13001", "국고채10년", 900L,
			"region = 'DOMESTIC', asset_path = '채권 > 국공채 > 장기', is_short_term_cash = false");
		etf("H13002", "단기통안채", 990L,
			"region = 'DOMESTIC', asset_path = '채권 > 국공채 > 단기', is_short_term_cash = true");
		etf("H13003", "미국국채", 995L, "region = 'US', asset_path = '채권 > 국공채 > 장기', is_short_term_cash = false");
		etf("H13004", "회사채", 999L, "region = 'DOMESTIC', asset_path = '채권 > 회사채', is_short_term_cash = false");

		assertThat(tickers(DOMESTIC_BOND)).containsExactly("H13001");
	}

	@Test
	@DisplayName("커버드콜: 상품명에 커버드콜이 있는 ETF")
	void coveredCall() {
		etf("H14001", "KODEX 미국배당커버드콜액티브", 900L, "region = 'US'");
		etf("H14002", "KODEX 미국배당", 990L, "region = 'US'");

		assertThat(tickers(COVERED_CALL)).containsExactly("H14001");
	}

	@Test
	@DisplayName("리츠: 자산 경로가 '부동산'으로 시작하는 ETF")
	void reits() {
		etf("H15001", "TIGER 리츠부동산인프라", 900L, "asset_path = '부동산 > 리츠'");
		etf("H15002", "KODEX 200", 990L, "asset_path = '주식 > 시장대표'");

		assertThat(tickers(REITS)).containsExactly("H15001");
	}

	@Test
	@DisplayName("순자산총액 내림차순이고 같으면 종목코드순이다. 상장폐지와 순자산총액 결측은 후보가 아니다")
	void ordersAndExcludes() {
		etf("H16004", "커버드콜D", 500L, "region = 'US'");
		etf("H16002", "커버드콜B", 500L, "region = 'US'");
		etf("H16003", "커버드콜C", 900L, "region = 'US'");
		etf("H16005", "커버드콜 결측", null, "region = 'US'");
		etf("H16001", "커버드콜 상폐", 999L, "region = 'US', listing_status = 'DELISTED'");
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES ('H16006', '커버드콜 시세없음', 'LISTED', ?, ?)", NOW, NOW);

		assertThat(tickers(COVERED_CALL)).containsExactly("H16003", "H16002", "H16004");
	}

	@Test
	@DisplayName("후보는 limit개까지만 읽는다")
	void respectsLimit() {
		for (int number = 1; number <= 8; number++) {
			etf("H1700" + number, "커버드콜" + number, 1000L - number, "region = 'US'");
		}

		assertThat(mapper.findCandidates(COVERED_CALL, 6)).hasSize(6);
	}

	@Test
	@DisplayName("세트 안에서 같은 ETF는 앞 카드가 쓰고, 뒤 카드는 순자산총액 다음 순위가 대표다")
	void noDuplicateInSet() {
		// 커버드콜이면서 반도체 테마. 커버드콜(1번 카드)·반도체(5번 카드) 모두에서 1위다
		etf("H18001", "반도체커버드콜", 990L, "themes = JSON_ARRAY('반도체')");
		etf("H18002", "반도체2위", 500L, "themes = JSON_ARRAY('반도체')");

		HomeEtfIndexResponse response = service.today();

		assertThat(ticker(response, COVERED_CALL)).isEqualTo("H18001");
		assertThat(ticker(response, SEMICONDUCTOR)).isEqualTo("H18002");
	}

	@Test
	@DisplayName("같은 KST 날짜에 공개본이 바뀌면 홈 INDEX 순서는 그대로이고 대표 ETF는 바뀐 공개본의 1위를 따른다")
	void followsPublishedData() {
		etf("H19001", "반도체A", 900L, "themes = JSON_ARRAY('반도체')");
		etf("H19002", "반도체B", 800L, "themes = JSON_ARRAY('반도체')");
		HomeEtfIndexResponse before = service.today();

		// 공개 트랜잭션이 etf_current_price를 새 기준일 값으로 다시 만든 상황
		jdbc.update("UPDATE etf_current_price SET net_assets = 1000 WHERE ticker = 'H19002'");
		// 실제 요청은 트랜잭션이 따로라 MyBatis 1차 캐시를 공유하지 않는다. 테스트는 한 트랜잭션이라 비운다
		sqlSession.clearCache();
		HomeEtfIndexResponse after = service.today();

		assertThat(after.baseDate()).isEqualTo(before.baseDate());
		assertThat(after.items()).extracting(HomeEtfIndexItem::homeIndex)
			.containsExactlyElementsOf(before.items().stream().map(HomeEtfIndexItem::homeIndex).toList());
		assertThat(ticker(before, SEMICONDUCTOR)).isEqualTo("H19001");
		assertThat(ticker(after, SEMICONDUCTOR)).isEqualTo("H19002");
	}

	@Test
	@DisplayName("대표 ETF에 종목코드·상품명·자산 유형·지역을 담는다")
	void returnsItemValues() {
		etf("H20001", "TIGER 리츠부동산인프라", 900L,
			"asset_path = '부동산 > 리츠', asset_class = 'REAL_ESTATE', region = 'DOMESTIC'");

		HomeEtfIndexItem reits = service.today().items().stream().filter(item -> item.homeIndex() == REITS)
			.findFirst().orElseThrow();

		assertThat(reits.ticker()).isEqualTo("H20001");
		assertThat(reits.name()).isEqualTo("TIGER 리츠부동산인프라");
		assertThat(reits.assetClass()).isEqualTo("REAL_ESTATE");
		assertThat(reits.region()).isEqualTo("DOMESTIC");
	}

	private List<String> tickers(HomeIndex homeIndex) {
		return mapper.findCandidates(homeIndex, 10).stream().map(HomeEtfIndexCandidate::getTicker).toList();
	}

	private static String ticker(HomeEtfIndexResponse response, HomeIndex homeIndex) {
		return response.items().stream().filter(item -> item.homeIndex() == homeIndex).findFirst().orElseThrow()
			.ticker();
	}

	/** 상장 ETF 한 개와 현재가 행을 넣고, columns로 etf 컬럼을 덧붙여 바꾼다. netAssets가 null이면 순자산총액 결측이다. */
	private void etf(String ticker, String name, Long netAssets, String columns) {
		jdbc.update(
			"INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, 'LISTED', ?, ?)",
			ticker, name, NOW, NOW);
		jdbc.update("UPDATE etf SET " + columns + " WHERE ticker = ?", ticker);
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES (?, '2026-12-07', 10000, 0, 0, ?, false)", ticker, netAssets);
	}
}
