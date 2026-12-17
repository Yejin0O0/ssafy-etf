package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;

/**
 * 검색어로 좁힌 일반 목록(검색 중 목록)의 실제 DB 조회 (MVP-S01·S02, Issue #93).
 */
@DbTest
@Import(EtfListService.class)
class EtfListSearchFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));
	private static final LocalDate BASE_DATE = LocalDate.parse("2026-12-07");

	@Autowired
	private EtfListService service;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private EtfListMapper mapper;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		// 로컬 DB에 더미 ETF가 있어도 이 테스트의 ETF만 목록에 남게 한다. 테스트가 끝나면 롤백된다
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED'");
		jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, '2026-12-07', ?) "
			+ "ON DUPLICATE KEY UPDATE published_base_date = '2026-12-07'", NOW);
	}

	@ParameterizedTest
	@ValueSource(strings = {"kodex200", "KODEX 200", "Kodex  200", "ＫＯＤＥＸ　２００"})
	@DisplayName("대소문자·공백·전각 문자가 달라도 KODEX 200과 같은 결과를 낸다")
	void sameResultRegardlessOfCaseWhiteSpaceAndWidth(String query) {
		listed("S10001", "KODEX 200", 100L);
		listed("S10002", "KODEX 200선물인버스2X", 50L);
		listed("S10003", "TIGER 200", 300L);

		assertThat(tickers(query, EtfListSort.RELEVANCE)).containsExactly("S10001", "S10002");
	}

	@Test
	@DisplayName("종목코드 일부로 찾을 수 있다")
	void findsByPartOfTicker() {
		listed("069500", "KODEX 200", 100L);
		listed("S11001", "TIGER 200", 300L);

		assertThat(tickers("0695", EtfListSort.RELEVANCE)).containsExactly("069500");
	}

	@Test
	@DisplayName("특수문자가 들어간 검색어도 글자 그대로 매칭된다")
	void matchesSpecialCharactersLiterally() {
		listed("S12001", "TIGER 미국S&P500", 300L);
		listed("S12002", "KODEX 미국SP500", 200L);

		assertThat(tickers("S&P500", EtfListSort.RELEVANCE)).containsExactly("S12001");
	}

	@ParameterizedTest
	@ValueSource(strings = {"_", "%", "\\"})
	@DisplayName("_·%·\\만 넣은 검색어는 모든 ETF를 돌려주지 않고 그 글자가 든 ETF만 돌려준다")
	void wildcardCharactersAreNotWildcards(String query) {
		listed("S13001", "KODEX 200", 100L);
		listed("S13002", "TEST_%\\ETF", 200L);

		EtfListResponse response = service.list(keyword(query), EtfListSort.RELEVANCE, 0, 20, null);

		assertThat(response.items()).extracting(EtfListItem::ticker).containsExactly("S13002");
		assertThat(response.page().totalCount()).isEqualTo(1L);
	}

	@Test
	@DisplayName("관련도순은 완전 일치 → 앞부분 일치 → 포함이고, 같은 단계는 순자산총액 큰 순, 빈 값은 그 단계 맨 아래, 그다음 종목코드순이다")
	void ordersByRelevance() {
		listed("S14001", "ACE 반도체", 999L); // 포함
		listed("S14002", "반도체", null); // 완전 일치, 순자산총액 없음
		listed("S14003", "반도체", 10L); // 완전 일치
		listed("S14004", "반도체TOP10", 5L); // 앞부분 일치
		listed("S14005", "반도체 레버리지", 5L); // 앞부분 일치, 같은 값은 종목코드순
		listed("S14006", "반도체소부장", null); // 앞부분 일치, 순자산총액 없음
		listed("S14007", "KODEX 반도체", 1L); // 포함
		listed("S14008", "KODEX 200", 5000L); // 불일치

		assertThat(tickers("반도체", EtfListSort.RELEVANCE))
			.containsExactly("S14003", "S14002", "S14004", "S14005", "S14006", "S14001", "S14007");
	}

	@ParameterizedTest
	@EnumSource(value = EtfListSort.class, names = "RELEVANCE", mode = EnumSource.Mode.EXCLUDE)
	@DisplayName("검색어와 함께 다른 네 정렬을 주면 좁혀진 ETF가 그 정렬로 나온다")
	void otherSortsWithKeyword(EtfListSort sort) {
		priced("S15001", "반도체", "0.30", "1.0", 100L, 300L);
		priced("S15002", "KODEX 반도체", "0.10", "3.0", 300L, 100L);
		priced("S15003", "반도체TOP10", "0.20", "2.0", 200L, 200L);
		priced("S15004", "TIGER 200", "0.01", "9.0", 900L, 900L);

		List<String> expected = switch (sort) {
			case NET_ASSETS_DESC -> List.of("S15001", "S15003", "S15002");
			case TOTAL_FEE_ASC, CHANGE_RATE_DESC, TRADE_VALUE_DESC -> List.of("S15002", "S15003", "S15001");
			case RELEVANCE -> throw new IllegalArgumentException();
		};
		assertThat(tickers("반도체", sort)).containsExactlyElementsOf(expected);
	}

	@ParameterizedTest
	@EnumSource(EtfListSort.class)
	@DisplayName("자연어 검색으로 좁힌 ETF는 관련도순이면 정해진 순위로, 다른 정렬이면 같은 집합이 그 정렬로 나온다 (MVP-L10)")
	void semanticMatchesKeepSetAcrossSorts(EtfListSort sort) {
		priced("S20001", "가", "0.30", "1.0", 100L, 300L);
		priced("S20002", "나", "0.10", "3.0", 300L, 100L);
		priced("S20003", "다", "0.20", "2.0", 200L, 200L);
		priced("S20004", "라", "0.01", "9.0", 900L, 900L);
		EtfSearchResult search = new EtfSearchResult(List.of(new EtfSearchMatch("S20003", SearchMatchType.SEMANTIC, 0),
			new EtfSearchMatch("S20001", SearchMatchType.SEMANTIC, 1),
			new EtfSearchMatch("S20002", SearchMatchType.SEMANTIC, 2)), null);

		List<String> tickers = service.list(search, sort, 0, 20, null).items().stream().map(EtfListItem::ticker)
			.toList();

		List<String> expected = switch (sort) {
			case RELEVANCE -> List.of("S20003", "S20001", "S20002");
			case NET_ASSETS_DESC -> List.of("S20001", "S20003", "S20002");
			case TOTAL_FEE_ASC, CHANGE_RATE_DESC, TRADE_VALUE_DESC -> List.of("S20002", "S20003", "S20001");
		};
		assertThat(tickers).containsExactlyElementsOf(expected);
	}

	@Test
	@DisplayName("자연어 검색 대상은 상장 ETF의 분류·정렬 값을 읽고, 운용사 허용값은 상장 ETF의 운용사만이다 (MVP-L10)")
	void readsSemanticSearchTargetsAndIssuers() {
		priced("S21001", "가", "0.30", "1.0", 100L, 300L);
		jdbc.update("UPDATE etf SET asset_class = 'STOCK', region = 'US', themes = '[\"반도체\"]', yield_multiple = 2, "
			+ "currency_hedged = true, issuer = '가나자산운용', distribution_rate = 1.5 WHERE ticker = 'S21001'");
		jdbc.update("INSERT INTO etf_risk_level (ticker, risk_level, calc_base_date) "
			+ "VALUES ('S21001', 2, '2026-12-07')");
		listed("S21002", "나", null);
		jdbc.update("INSERT INTO etf (ticker, name, issuer, listing_status, created_at, updated_at) "
			+ "VALUES ('S21003', '다', '폐지자산운용', 'DELISTED', ?, ?)", NOW, NOW);

		assertThat(mapper.findSemanticSearchTargets()).containsExactlyInAnyOrder(
			new SemanticSearchTargetRow("S21001", "STOCK", "US", "[\"반도체\"]", 2, new BigDecimal("2.00"), true,
				"가나자산운용", new BigDecimal("0.300000"), new BigDecimal("1.500000"), 300L),
			new SemanticSearchTargetRow("S21002", null, null, null, null, null, null, null, null, null, null));
		assertThat(mapper.findListedIssuers()).containsExactly("가나자산운용");
	}

	@Test
	@DisplayName("검색어 없이 관련도순을 주면 순자산총액순으로 나온다")
	void relevanceWithoutKeywordIsNetAssets() {
		listed("S16001", "A", 100L);
		listed("S16002", "B", 300L);
		listed("S16003", "C", null);

		EtfListResponse relevance = service.list(null, EtfListSort.RELEVANCE, 0, 20, null);

		assertThat(relevance.items()).extracting(EtfListItem::ticker).containsExactly("S16002", "S16001", "S16003");
		assertThat(relevance.items()).extracting(EtfListItem::matchType).containsOnlyNulls();
	}

	@Test
	@DisplayName("레버리지·인버스 ETF도 결과에 있고 상장폐지 ETF는 없다")
	void keepsLeverageAndInverseButNotDelisted() {
		listed("S17001", "KODEX 레버리지", 100L);
		listed("S17002", "KODEX 인버스", 200L);
		listed("S17003", "KODEX 200", 300L);
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker = 'S17001'");
		jdbc.update("UPDATE etf SET yield_multiple = -1 WHERE ticker = 'S17002'");
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'S17003'");

		assertThat(tickers("kodex", EtfListSort.RELEVANCE)).containsExactlyInAnyOrder("S17001", "S17002");
	}

	@Test
	@DisplayName("검색어가 있으면 각 항목에 matchType이 있다")
	void eachItemHasMatchType() {
		listed("S18001", "반도체", 100L);
		listed("S18002", "반도체TOP10", 100L);
		listed("S18003", "KODEX 반도체", 100L);

		assertThat(service.list(keyword("반도체"), EtfListSort.RELEVANCE, 0, 20, null).items())
			.extracting(EtfListItem::matchType)
			.containsExactly(SearchMatchType.EXACT, SearchMatchType.PREFIX, SearchMatchType.CONTAINS);
	}

	@Test
	@DisplayName("공백만 있는 검색어는 검색어가 없는 것과 같다")
	void blankKeywordIsNoKeyword() {
		listed("S19001", "A", 100L);
		listed("S19002", "B", 300L);

		assertThat(SearchKeyword.from(" 　")).isEmpty();
		EtfListResponse response = service.list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null);

		assertThat(response.items()).extracting(EtfListItem::ticker).containsExactly("S19002", "S19001");
		assertThat(response.page().totalCount()).isEqualTo(2L);
	}

	@Test
	@DisplayName("검색어가 있어도 page·size, hasNext·totalCount, 기준일이 같은 규칙으로 동작한다")
	void paginationAndBaseDateWithKeyword() {
		for (int number = 1; number <= 7; number++) {
			listed("S2000" + number, "반도체" + number, 1000L - number);
		}
		listed("S20008", "TIGER 200", 5000L);

		EtfListResponse first = service.list(keyword("반도체"), EtfListSort.RELEVANCE, 0, 3, null);
		EtfListResponse last = service.list(keyword("반도체"), EtfListSort.RELEVANCE, 2, 3, BASE_DATE);
		EtfListResponse beyond = service.list(keyword("반도체"), EtfListSort.RELEVANCE, 3, 3, BASE_DATE);

		assertThat(first.baseDate()).isEqualTo(BASE_DATE);
		assertThat(first.page().totalCount()).isEqualTo(7L);
		assertThat(first.page().hasNext()).isTrue();
		assertThat(first.items()).extracting(EtfListItem::ticker).containsExactly("S20001", "S20002", "S20003");
		assertThat(last.page().hasNext()).isFalse();
		assertThat(last.items()).extracting(EtfListItem::ticker).containsExactly("S20007");
		assertThat(beyond.items()).isEmpty();
	}

	@Test
	@DisplayName("검색어가 있어도 기준일이 바뀌면 기준일 바뀜이다")
	void baseDateChangedWithKeyword() {
		listed("S21001", "반도체", 100L);

		assertThatThrownBy(
			() -> service.list(keyword("반도체"), EtfListSort.RELEVANCE, 1, 20, LocalDate.parse("2026-12-04")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED));
	}

	@Test
	@DisplayName("맞는 ETF가 없으면 빈 items와 totalCount 0이다")
	void noMatchIsEmpty() {
		listed("S22001", "KODEX 200", 100L);

		EtfListResponse response = service.list(keyword("없는종목"), EtfListSort.RELEVANCE, 0, 20, null);

		assertThat(response.items()).isEmpty();
		assertThat(response.page().totalCount()).isZero();
		assertThat(response.page().hasNext()).isFalse();
		assertThat(response.baseDate()).isEqualTo(BASE_DATE);
	}

	@Test
	@DisplayName("공개 전 신규 상장 종목은 준비 테이블과 시세 행이 있어도 목록·검색에 나오지 않는다 (Issue #215)")
	void newListingHiddenBeforePublish() {
		listed("S12001", "가짜 공개 ETF", 100L);
		jdbc.update("INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at) "
			+ "VALUES ('S12002', '가짜 신규 ETF', 'LISTED', ?, ?)", NOW, NOW);
		jdbc.update("INSERT INTO etf_price_daily (ticker, base_date, close_price, net_assets, collected_at) "
			+ "VALUES ('S12002', ?, 10000, 999, ?)", BASE_DATE, NOW);
		jdbc.update("INSERT INTO etf_current_price_staging (ticker, price_base_date, close_price, net_assets, "
			+ "is_stale) VALUES ('S12002', ?, 10000, 999, false)", BASE_DATE);

		assertThat(service.list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null).items())
			.extracting(EtfListItem::ticker).containsExactly("S12001");
		assertThat(tickers("가짜", EtfListSort.RELEVANCE)).containsExactly("S12001");
		assertThat(tickers("S12002", EtfListSort.RELEVANCE)).isEmpty();
	}

	/** 종목 검색 결과. 자연어 검색(GMS)은 이 테스트에서 부르지 않는다 */
	private EtfSearchResult keyword(String query) {
		SearchKeyword keyword = SearchKeyword.from(query).orElseThrow();
		return new EtfSearchResult(EtfSearchService.matchNames(mapper.findListedSearchTargets(), keyword), null);
	}

	private List<String> tickers(String query, EtfListSort sort) {
		return service.list(keyword(query), sort, 0, 20, null).items().stream().map(EtfListItem::ticker).toList();
	}

	private void listed(String ticker, String name, Long netAssets) {
		etf(ticker, name);
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES (?, '2026-12-07', 10000, 0, 0, ?, false) "
			+ "ON DUPLICATE KEY UPDATE net_assets = VALUES(net_assets)", ticker, netAssets);
	}

	private void priced(String ticker, String name, String totalFee, String changeRate, Long tradeValue,
		Long netAssets) {
		etf(ticker, name);
		jdbc.update("INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, "
			+ "trade_value, net_assets, is_stale) VALUES (?, '2026-12-07', 10000, ?, ?, ?, false)", ticker,
			new BigDecimal(changeRate), tradeValue, netAssets);
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee) VALUES (?, ?)", ticker, new BigDecimal(totalFee));
	}

	private void etf(String ticker, String name) {
		jdbc.update(
			"INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, 'LISTED', ?, ?) "
				+ "ON DUPLICATE KEY UPDATE name = VALUES(name), listing_status = 'LISTED'",
			ticker, name, NOW, NOW);
	}
}
