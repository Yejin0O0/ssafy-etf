package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.etf.EtfCompareCandidatesResponse;
import com.ssafy.etf.etf.EtfCompareCandidatesService;
import com.ssafy.etf.etf.HoldingOverlapCandidate;
import com.ssafy.etf.etf.SameIndexCandidate;
import com.ssafy.etf.support.DbTest;

/**
 * 더미 ETF 데이터(dummy-data/R__etf.sql)가 목록·상세 화면의 경우를 모두 담고 다시 적용해도 겹치지 않는다 (Issue #35).
 * <p>
 * 스크립트를 테스트 트랜잭션 안에서 직접 실행하고 롤백한다. 날짜 placeholder는 처음 데이터를 만든 2026-12-07에서 먼 때({@link #NOW})와 가짜
 * 휴장일로 계산해 Flyway처럼 바꿔 넣는다(Issue #241). Docker가 없으면 {@code TEST_DB=local}로 로컬 MySQL에서 돈다.
 * dummy 프로필이 이 스크립트를 실제로 적용하는지는 {@link DummyProfileMigrationTest}가 본다(Docker 전용).
 */
@DbTest
@Import(EtfCompareCandidatesService.class)
class DummyEtfDataTest {

	private static final String DUMMY = "ticker LIKE 'D%'";

	/** 더미 데이터를 적용하는 때. 수요일 13:00 뒤라 기대 기준일은 화요일(2027-03-09)이다 */
	private static final Instant NOW = LocalDateTime.parse("2027-03-10T14:00").atZone(TradingCalendar.KOREA)
		.toInstant();

	/** 가짜 휴장일(월요일). 거래일 수와 달력 날 수가 달라지게 한다 */
	private static final TradingCalendar CALENDAR = new TradingCalendar(List.of(LocalDate.parse("2027-03-08")));

	/** 카드 안전 필터의 만료 거래일 수 (ADR 0028) */
	private static final int CARD_STALE_TRADING_DAYS = 5;

	private static final List<String> PUBLISHED_TABLES = List.of("etf", "etf_price_daily", "etf_current_price",
		"etf_fee", "etf_holding", "etf_holding_top10_snapshot", "etf_distribution", "etf_risk_level");

	private static final List<String> STAGING_TABLES = List.of("etf_staging", "etf_current_price_staging",
		"etf_fee_staging", "etf_holding_staging", "etf_distribution_staging", "etf_risk_level_staging");

	/** 실제 운용사 브랜드·기업·지수 이름. 주석을 뺀 더미 SQL에 나오면 안 된다 */
	private static final Pattern REAL_NAMES = Pattern.compile(
		"\\b(KODEX|TIGER|KBSTAR|RISE|ACE|SOL|HANARO|ARIRANG|KOSEF|PLUS|TIMEFOLIO|KoAct|WON|BNK|TREX|UNICORN|KIWOOM"
			+ "|KOSPI|KOSDAQ|NASDAQ|MSCI|FTSE|KRX|KOFR|Apple|NVIDIA|Microsoft|Tesla)\\b"
			+ "|삼성|하이닉스|현대차|카카오|네이버|애플|엔비디아|마이크로소프트|테슬라|코스피|코스닥|나스닥|S&P");

	@Autowired
	private DataSource dataSource;

	@Autowired
	private EtfCompareCandidatesService compareCandidatesService;

	private JdbcTemplate jdbc;

	@BeforeEach
	void applyDummyData() {
		jdbc = new JdbcTemplate(dataSource);
		DummyEtfScript.apply(dataSource, CALENDAR, NOW);
	}

	@Test
	@DisplayName("공개 기준일이 있고, 시세 이력·상위 10종목·종가 스냅샷의 기준일이 공개 기준일 이하다")
	void publishesDummyEtfsAtPublishedBaseDate() {
		LocalDate published = publishedBaseDate();

		assertThat(count("etf", DUMMY)).isGreaterThanOrEqualTo(30);
		assertThat(jdbc.queryForObject("SELECT MAX(base_date) FROM etf_price_daily WHERE " + DUMMY, LocalDate.class))
			.isEqualTo(published);
		assertThat(count("etf_price_daily", DUMMY + " AND base_date > '" + published + "'")).isZero();
		assertThat(count("etf_holding_top10_snapshot", DUMMY + " AND base_date > '" + published + "'")).isZero();
		assertThat(count("etf_current_price", DUMMY + " AND price_base_date > '" + published + "'")).isZero();
	}

	@Test
	@DisplayName("공개 기준일이 서버를 켠 때의 기대 기준일이고, 종가 미갱신이 아닌 상장 ETF는 카드 데이터 기준일이 5거래일 만료에 걸리지 않는다 (Issue #241)")
	void keepsCardDataFreshAtExpectedBaseDate() {
		LocalDate expected = CALENDAR.expectedBaseDate(NOW);
		assertThat(publishedBaseDate()).isEqualTo(expected);

		List<Map<String, Object>> rows = jdbc.queryForList("""
			SELECT e.ticker, LEAST(c.price_base_date, e.etfro_last_success_date) AS card_data_base_date
			FROM etf e JOIN etf_current_price c ON c.ticker = e.ticker
			WHERE e.ticker LIKE 'D%' AND e.listing_status = 'LISTED' AND NOT c.is_stale
			""");
		List<Object> expired = rows.stream()
			.filter(row -> CALENDAR.isAtLeastTradingDaysOlder(toDate(row.get("card_data_base_date")), expected,
				CARD_STALE_TRADING_DAYS))
			.map(row -> row.get("ticker"))
			.toList();

		assertThat(rows).hasSizeGreaterThanOrEqualTo(29);
		assertThat(expired).isEmpty();
	}

	@Test
	@DisplayName("종가 미갱신·상장폐지 더미는 공개 기준일에서 정한 거래일 수만큼 떨어져 있다 (Issue #241)")
	void keepsTradingDayGapsOfStaleAndDelistedEtfs() {
		assertThat(lastPriceDate("D00031")).as("종가 미갱신").isEqualTo(tradingDaysBefore(2));
		assertThat(count("etf_current_price", "ticker = 'D00031' AND is_stale")).isOne();

		assertThat(lastPriceDate("D00032")).as("상장폐지, 폐지일 있음").isEqualTo(tradingDaysBefore(4));
		assertThat(etfDate("D00032", "missing_since")).isEqualTo(tradingDaysBefore(3));
		assertThat(etfDate("D00032", "delisted_detected_on")).isEqualTo(tradingDaysBefore(3));
		assertThat(etfDate("D00032", "delisted_on")).isEqualTo(tradingDaysBefore(3));
		assertThat(etfDate("D00032", "etfro_last_success_date")).isEqualTo(tradingDaysBefore(4));

		assertThat(lastPriceDate("D00033")).as("상장폐지, 폐지일 미확인").isEqualTo(tradingDaysBefore(5));
		assertThat(etfDate("D00033", "delisted_detected_on")).isEqualTo(tradingDaysBefore(4));
		assertThat(etfDate("D00033", "delisted_on")).isNull();

		assertThat(etfDate("D00001", "etfro_as_of")).as("ETFro 기준일").isEqualTo(tradingDaysBefore(1));
		assertThat(etfDate("D00001", "etfro_last_success_date")).isEqualTo(tradingDaysBefore(0));
	}

	private static LocalDate tradingDaysBefore(int days) {
		return TradingDayPlaceholders.at(CALENDAR, NOW).tradingDays().get(days);
	}

	private LocalDate lastPriceDate(String ticker) {
		return jdbc.queryForObject("SELECT MAX(base_date) FROM etf_price_daily WHERE ticker = ?", LocalDate.class,
			ticker);
	}

	private LocalDate etfDate(String ticker, String column) {
		return jdbc.queryForObject("SELECT " + column + " FROM etf WHERE ticker = ?", LocalDate.class, ticker);
	}

	private static LocalDate toDate(Object value) {
		return value instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : (LocalDate)value;
	}

	@Test
	@DisplayName("준비 테이블에는 더미 ETF를 넣지 않는다")
	void leavesStagingTablesEmpty() {
		for (String table : STAGING_TABLES) {
			assertThat(count(table, DUMMY)).as(table).isZero();
		}
	}

	@Test
	@DisplayName("더미 ETF마다 종가 스냅샷·시세 이력·구성종목·상위 10종목·비용·위험 수준 행이 있다")
	void everyDummyEtfHasDetailRows() {
		for (String table : List.of("etf_current_price", "etf_price_daily", "etf_holding",
			"etf_holding_top10_snapshot", "etf_fee", "etf_risk_level")) {
			assertThat(dummyEtfsWithout(table)).as(table).isEmpty();
		}
	}

	@Test
	@DisplayName("종가 스냅샷은 가장 최근 시세 행과 같고, 공개 기준일보다 오래되면 종가 미갱신이다")
	void currentPriceMatchesLatestDailyPrice() {
		Integer mismatched = jdbc.queryForObject("""
			SELECT COUNT(*) FROM etf_current_price c
			JOIN etf_price_daily d ON d.ticker = c.ticker AND d.base_date = c.price_base_date
			JOIN publish_state p ON p.id = 1
			WHERE c.ticker LIKE 'D%'
				AND (c.close_price <> d.close_price
				OR c.net_assets <> d.net_assets
				OR c.price_base_date <> (SELECT MAX(base_date) FROM etf_price_daily x WHERE x.ticker = c.ticker)
				OR c.is_stale <> (c.price_base_date < p.published_base_date)
				OR (c.is_stale AND (c.change_rate IS NOT NULL OR c.trade_value IS NOT NULL))
				OR (NOT c.is_stale AND (c.change_rate IS NULL OR c.trade_value IS NULL)))
			""", Integer.class);

		assertThat(mismatched).isZero();
		assertThat(count("etf_current_price", DUMMY)).isEqualTo(count("etf", DUMMY));
	}

	@Test
	@DisplayName("분배 주기가 최근 12개월 분배금 건수와 맞는다")
	void distributionsMatchDistributionFrequency() {
		List<Map<String, Object>> rows = jdbc.queryForList("""
			SELECT e.ticker, e.distribution_frequency,
				(SELECT COUNT(*) FROM etf_distribution d
				WHERE d.ticker = e.ticker
				AND d.record_date > DATE_SUB(p.published_base_date, INTERVAL 12 MONTH)) AS paid
			FROM etf e JOIN publish_state p ON p.id = 1
			WHERE e.ticker LIKE 'D%'
			""");
		List<String> wrong = rows.stream()
			.filter(row -> !matchesFrequency((String)row.get("distribution_frequency"),
				((Number)row.get("paid")).intValue()))
			.map(row -> row.get("ticker") + " " + row.get("distribution_frequency") + " " + row.get("paid") + "회")
			.toList();

		assertThat(wrong).isEmpty();
		assertThat(distinctValues("distribution_frequency"))
			.contains("MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL", "NONE", "UNDETERMINED");
		assertThat(count("etf", DUMMY + " AND distribution_frequency IS NULL")).as("정보 미확인").isPositive();
	}

	@Test
	@DisplayName("D00028은 기준일이 이동해도 상장 다음 달 말에 분배금 한 건이 있다")
	void keepsOneDistributionForRecentlyListedEtf() {
		assertThat(jdbc.queryForList(
			"SELECT record_date FROM etf_distribution WHERE ticker = 'D00028'", LocalDate.class))
			.containsExactly(LocalDate.parse("2027-01-31"));
	}

	@Test
	@DisplayName("기본 정보·비용·위험 수준·구성종목의 기준일이 채워져 있다")
	void fillsBaseDates() {
		assertThat(count("etf", DUMMY + " AND (holdings_as_of IS NULL OR etfro_as_of IS NULL"
			+ " OR etfro_last_success_date IS NULL OR listed_date IS NULL)")).isZero();
		assertThat(count("etf_fee", DUMMY + " AND as_of IS NULL")).isZero();
		// 수집 코드처럼 스냅샷은 ETFro 마지막 성공일에 있다. 임베딩 입력이 이 날짜의 행을 읽는다(Issue #262)
		assertThat(count("etf_holding_top10_snapshot s", "s.ticker LIKE 'D%' AND s.base_date <> "
			+ "(SELECT etfro_last_success_date FROM etf e WHERE e.ticker = s.ticker)")).isZero();
	}

	@Test
	@DisplayName("레버리지와 인버스 ETF가 들어 있다")
	void includesLeverageAndInverse() {
		assertThat(count("etf", DUMMY + " AND yield_multiple > 1")).isPositive();
		assertThat(count("etf", DUMMY + " AND yield_multiple < 0")).isPositive();
	}

	@Test
	@DisplayName("상장 상태인 종가 미갱신 ETF가 들어 있다")
	void includesStaleListedEtf() {
		assertThat(count("etf_current_price c JOIN etf e ON e.ticker = c.ticker",
			"c.ticker LIKE 'D%' AND c.is_stale AND e.listing_status = 'LISTED'")).isPositive();
	}

	@Test
	@DisplayName("상장폐지 ETF가 폐지일이 있는 것과 없는 것으로 들어 있다")
	void includesDelistedEtfs() {
		String delisted = DUMMY + " AND listing_status = 'DELISTED' AND delisted_detected_on IS NOT NULL"
			+ " AND missing_since IS NOT NULL";

		assertThat(count("etf", delisted + " AND delisted_on IS NOT NULL")).isPositive();
		assertThat(count("etf", delisted + " AND delisted_on IS NULL")).isPositive();
		assertThat(count("etf", DUMMY + " AND listing_status = 'LISTED' AND delisted_on IS NOT NULL")).isZero();
	}

	@Test
	@DisplayName("결측 사유 미확인·미공개·해당 없음·확인 중이 나오는 ETF가 들어 있다")
	void includesMissingValues() {
		assertThat(count("etf", DUMMY + " AND asset_class IS NULL AND asset_path IS NULL")).as("미확인").isPositive();
		assertThat(count("etf_fee", DUMMY + " AND total_fee IS NULL")).as("총보수 미확인").isPositive();
		assertThat(count("etf_holding", DUMMY + " AND weight IS NULL AND NOT is_cash_or_derivative"))
			.as("구성 비중 미공개").isPositive();
		assertThat(count("etf e JOIN publish_state p ON p.id = 1", "e.ticker LIKE 'D%' AND e.return_1y IS NULL"
			+ " AND e.listed_date > DATE_SUB(p.published_base_date, INTERVAL 1 YEAR)"))
			.as("상장 1년 미만이라 1년 수익률 해당 없음").isPositive();
		assertThat(count("etf_risk_level", DUMMY + " AND risk_level IS NULL AND missing_reason = 'CHECKING'"))
			.as("위험 수준 확인 중").isPositive();
		assertThat(count("etf_risk_level", DUMMY + " AND risk_level IS NULL AND missing_reason IS NULL"))
			.as("위험 수준 미확인").isPositive();
	}

	@Test
	@DisplayName("자산 유형과 투자 지역의 값이 모두 한 번 이상 나온다")
	void includesEveryAssetClassAndRegion() {
		assertThat(distinctValues("asset_class"))
			.contains("STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER");
		assertThat(distinctValues("region")).contains("DOMESTIC", "US", "OTHER_OVERSEAS");
		assertThat(count("etf", DUMMY + " AND asset_class <> 'STOCK' AND region <> 'DOMESTIC'"))
			.as("주식이 아닌 해외 ETF").isPositive();
	}

	@Test
	@DisplayName("시장대표 ETF와 단기 자금용 ETF가 들어 있다")
	void includesMarketRepresentativeAndShortTermCash() {
		assertThat(count("etf", DUMMY + " AND is_market_representative")).isPositive();
		assertThat(count("etf", DUMMY + " AND is_short_term_cash")).isPositive();
	}

	@Test
	@DisplayName("테마에 반도체 · AI·기술 · 2차전지가 관심 분야와 같은 글자로 들어 있다")
	void includesInterestTopicThemes() {
		for (String theme : List.of("반도체", "AI·기술", "2차전지")) {
			assertThat(count("etf", DUMMY + " AND JSON_CONTAINS(themes, JSON_QUOTE('" + theme + "'))")).as(theme)
				.isPositive();
		}
		assertThat(count("etf", DUMMY + " AND JSON_LENGTH(themes) > 1")).as("테마 여러 개").isPositive();
	}

	@Test
	@DisplayName("구성종목은 테마별로 다르다. 같은 테마 ETF끼리는 구성종목명이 겹치고, 다른 테마와는 겹치지 않는다 (Issue #177)")
	void holdingsDifferByTheme() {
		// 반도체: D00007·D00011 / 2차전지: D00009·D00028 / 배당: D00026·D00027 / 시장대표(국내): D00001
		assertThat(holdingNames("D00007")).isEqualTo(holdingNames("D00011"));
		assertThat(holdingNames("D00009")).isEqualTo(holdingNames("D00028"));
		assertThat(holdingNames("D00026")).isEqualTo(holdingNames("D00027"));
		List<String> themes = List.of("D00007", "D00009", "D00027", "D00001", "D00008", "D00003");
		for (String a : themes) {
			for (String b : themes) {
				if (!a.equals(b)) {
					assertThat(holdingNames(a)).as(a + " · " + b).doesNotContainAnyElementsOf(holdingNames(b));
				}
			}
		}
	}

	@Test
	@DisplayName("현금을 뺀 구성종목은 종목명이 같으면 코드가 같고, 종목명이 다르면 코드가 다르다 (Issue #336)")
	void holdingCodeIsOnePerHoldingName() {
		String holdings = "etf_holding WHERE " + DUMMY + " AND NOT is_cash_or_derivative";

		assertThat(count("etf_holding", DUMMY + " AND NOT is_cash_or_derivative AND (code IS NULL OR code = '')"))
			.isZero();
		assertThat(jdbc.queryForList("SELECT name FROM " + holdings
			+ " GROUP BY name HAVING COUNT(DISTINCT CAST(code AS BINARY)) > 1", String.class)).as("코드가 둘 이상인 종목명")
			.isEmpty();
		assertThat(jdbc.queryForList("SELECT code FROM " + holdings
			+ " GROUP BY code HAVING COUNT(DISTINCT CAST(name AS BINARY)) > 1", String.class)).as("종목명이 둘 이상인 코드")
			.isEmpty();
	}

	@Test
	@DisplayName("국내 대표 ETF의 주요 종목 겹침 ETF는 3개 이상 겹친 국내 주식 ETF이고, 2개만 겹치거나 추종 배수가 다른 ETF는 빠진다 (Issue #336)")
	void domesticMarketEtfHasHoldingOverlapCandidates() {
		EtfCompareCandidatesResponse d00001 = compareCandidates("D00001");

		// D00030은 5개, D00025는 딱 3개 겹친다. D00002는 2개만 겹친다(세 번째 같은 종목은 D00002의 11위라 세지 않는다)
		assertThat(d00001.holdingOverlap())
			.extracting(HoldingOverlapCandidate::ticker, HoldingOverlapCandidate::overlapCount)
			.containsExactly(tuple("D00030", 5), tuple("D00025", 3));
		// 같은 지수·같은 구성종목(10개 겹침)이지만 추종 배수가 다른 D00013·D00014는 어느 목록에도 없다
		assertThat(d00001.sameIndex()).isEmpty();
		assertThat(d00001.holdingOverlap()).extracting(HoldingOverlapCandidate::ticker)
			.doesNotContain("D00013", "D00014");
		assertThat(compareCandidates("D00002").holdingOverlap()).as("2개만 겹친다").isEmpty();
		assertThat(compareCandidates("D00030").holdingOverlap()).extracting(HoldingOverlapCandidate::ticker)
			.containsExactly("D00001");
	}

	@Test
	@DisplayName("같은 지수 ETF는 겹침 목록에서 빠지고, 채권·원자재·부동산·통화 ETF는 겹치는 ETF가 없다 (Issue #336)")
	void sameIndexAndNonOverlappingEtfs() {
		EtfCompareCandidatesResponse d00003 = compareCandidates("D00003");

		assertThat(d00003.sameIndex()).extracting(SameIndexCandidate::ticker).containsExactly("D00004");
		assertThat(d00003.holdingOverlap()).extracting(HoldingOverlapCandidate::ticker).doesNotContain("D00004")
			.isNotEmpty();
		for (String ticker : List.of("D00016", "D00017", "D00018", "D00019", "D00020", "D00021", "D00022", "D00023",
			"D00024")) {
			assertThat(compareCandidates(ticker).holdingOverlap()).as(ticker).isEmpty();
		}
	}

	private EtfCompareCandidatesResponse compareCandidates(String ticker) {
		return compareCandidatesService.get(ticker);
	}

	/** 현금을 뺀 구성종목명 */
	private List<String> holdingNames(String ticker) {
		return jdbc.queryForList("SELECT name FROM etf_holding WHERE ticker = ? AND NOT is_cash_or_derivative "
			+ "ORDER BY holding_rank", String.class, ticker);
	}

	@Test
	@DisplayName("분류 값이 분류 규칙(classification.md)과 맞는다")
	void classificationFollowsRules() {
		Map<String, String> violations = new LinkedHashMap<>();
		violations.put("자산 유형", """
			asset_path IS NOT NULL AND asset_class <> CASE SUBSTRING_INDEX(asset_path, ' > ', 1)
				WHEN '주식' THEN 'STOCK' WHEN '채권' THEN 'BOND' WHEN '원자재' THEN 'COMMODITY'
				WHEN '부동산' THEN 'REAL_ESTATE' WHEN '통화' THEN 'CURRENCY' WHEN '혼합자산' THEN 'MIXED'
				ELSE 'OTHER' END
			OR (asset_path IS NULL AND asset_class IS NOT NULL)""");
		violations.put("투자 지역", """
			market_path IS NOT NULL AND region <> CASE
				WHEN market_path LIKE '국내%' THEN 'DOMESTIC' WHEN market_path LIKE '%미국%' THEN 'US'
				ELSE 'OTHER_OVERSEAS' END
			OR (market_path IS NULL AND region IS NOT NULL)""");
		violations.put("시장대표 여부", """
			(asset_path IS NULL OR yield_multiple IS NULL) AND is_market_representative IS NOT NULL
			OR asset_path IS NOT NULL AND yield_multiple IS NOT NULL AND is_market_representative <> (
				SUBSTRING_INDEX(SUBSTRING_INDEX(asset_path, ' > ', 2), ' > ', -1) = '시장대표'
				AND asset_path LIKE '% > %' AND yield_multiple = 1 AND name NOT LIKE '%커버드콜%')""");
		violations.put("단기 자금용", """
			theme_code IS NOT NULL AND asset_path IS NOT NULL AND is_short_term_cash <> (
				theme_code IN ('0108001', '0108002', '0108003', '0102004')
				OR asset_path IN ('채권 > 국공채 > 단기', '채권 > 혼합 > 단기'))
			OR (theme_code IS NULL OR asset_path IS NULL) AND is_short_term_cash IS NOT NULL""");
		violations.put("환헤지", """
			(region IS NULL OR region = 'DOMESTIC') AND currency_hedged IS NOT NULL
			OR region IN ('US', 'OTHER_OVERSEAS')
				AND currency_hedged <> (name LIKE '%(H)%' OR name LIKE '%(합성 H)%')""");
		violations.put("테마", """
			JSON_CONTAINS(themes, JSON_QUOTE('반도체'))
				<> (CONCAT(name, IFNULL(index_name_krx, '')) REGEXP '반도체|메모리|DRAM|낸드|CPU|필라델피아')
			OR JSON_CONTAINS(themes, JSON_QUOTE('AI·기술'))
				<> (CONCAT(name, IFNULL(index_name_krx, '')) REGEXP 'AI|인공지능|빅테크|생성형')
			OR JSON_CONTAINS(themes, JSON_QUOTE('2차전지'))
				<> (CONCAT(name, IFNULL(index_name_krx, '')) REGEXP '2차전지|배터리|전고체|리튬')""");

		violations.forEach((rule, condition) -> assertThat(
			jdbc.queryForList("SELECT ticker FROM etf WHERE " + DUMMY + " AND (" + condition + ")", String.class))
			.as(rule).isEmpty());
	}

	@Test
	@DisplayName("위험 수준이 변동성 구간·산출 방식과 맞는다(risk-level.md)")
	void riskLevelFollowsRules() {
		List<String> wrong = jdbc.queryForList("""
			SELECT ticker FROM etf_risk_level
			WHERE ticker LIKE 'D%' AND (
				volatility IS NOT NULL AND risk_level <> CASE
					WHEN volatility > 0.25 THEN 1 WHEN volatility > 0.15 THEN 2 WHEN volatility > 0.10 THEN 3
					WHEN volatility > 0.05 THEN 4 WHEN volatility > 0.005 THEN 5 ELSE 6 END
				OR method = 'STANDARD' AND weeks_used <> 156
				OR method = 'SHORT_HISTORY' AND weeks_used NOT BETWEEN 52 AND 155
				OR method = 'ASSET_CLASS' AND (weeks_used >= 52 OR volatility IS NOT NULL)
				OR risk_level IS NOT NULL AND method IS NULL)
			""", String.class);

		assertThat(wrong).isEmpty();
		assertThat(jdbc.queryForList("""
			SELECT r.ticker FROM etf_risk_level r
			JOIN (SELECT ticker, MIN(base_date) AS first_date FROM etf_price_daily GROUP BY ticker) h
				ON h.ticker = r.ticker
			WHERE r.ticker LIKE 'D%' AND r.weeks_used IS NOT NULL AND (
				h.first_date > DATE_SUB(r.calc_base_date, INTERVAL r.weeks_used WEEK)
				OR r.weeks_used < 156 AND h.first_date <= DATE_SUB(r.calc_base_date, INTERVAL r.weeks_used + 1 WEEK))
			""", String.class)).as("주간 수익률 개수와 시세 이력 기간").isEmpty();
		assertThat(count("etf_risk_level", DUMMY + " AND method = 'SHORT_HISTORY'")).isPositive();
		assertThat(count("etf_risk_level", DUMMY + " AND method = 'ASSET_CLASS'")).isPositive();
		assertThat(count("etf_risk_level r JOIN etf e ON e.ticker = r.ticker",
			"r.ticker LIKE 'D%' AND e.listing_status = 'DELISTED' AND r.calc_base_date > e.etfro_last_success_date"))
			.as("상장폐지 뒤 기준일").isZero();
	}

	@Test
	@DisplayName("시연용 예시 평가가 5명 이상인 ETF와 5명 미만인 ETF, 상장폐지 ETF 것이 들어 있고 다시 적용해도 겹치지 않는다")
	void includesDemoRatings() {
		String listed = "etf_ticker LIKE 'D%'"
			+ " AND etf_ticker IN (SELECT ticker FROM etf WHERE listing_status = 'LISTED')";

		assertThat(count("etf_rating_demo", listed + " AND like_count + dislike_count >= 5")).isPositive();
		assertThat(count("etf_rating_demo", listed + " AND like_count + dislike_count < 5")).isPositive();
		assertThat(count("etf_rating_demo", "etf_ticker IN (SELECT ticker FROM etf WHERE listing_status = 'DELISTED')"))
			.isPositive();
		int before = count("etf_rating_demo", "etf_ticker LIKE 'D%'");

		DummyEtfScript.apply(dataSource, CALENDAR, NOW);

		assertThat(count("etf_rating_demo", "etf_ticker LIKE 'D%'")).isEqualTo(before);
	}

	@Test
	@DisplayName("더미 데이터를 다시 적용해도 행이 겹치지 않고 오류가 나지 않는다")
	void reapplyingKeepsSameRows() {
		Map<String, Integer> before = countDummyRows();

		DummyEtfScript.apply(dataSource, CALENDAR, NOW);

		assertThat(countDummyRows()).isEqualTo(before);
		assertThat(count("publish_state", "1 = 1")).isOne();
	}

	@Test
	@DisplayName("종목코드는 실제 종목코드와 겹치지 않는 형식이고, 이름은 '더미'가 들어간 지어낸 이름이다")
	void usesMadeUpNamesAndCodes() throws IOException {
		assertThat(count("etf", "NOT ticker REGEXP '^D[0-9]{5}$' AND ticker LIKE 'D%'")).isZero();
		assertThat(count("etf", DUMMY + " AND (name NOT LIKE '%더미%' OR index_name_krx NOT LIKE '%더미%')")).isZero();
		assertThat(count("etf_holding", DUMMY + " AND NOT is_cash_or_derivative AND name NOT LIKE '%더미%'")).isZero();

		String sql = Files.readAllLines(DummyEtfScript.PATH, StandardCharsets.UTF_8).stream()
			.filter(line -> !line.strip().startsWith("--"))
			.collect(Collectors.joining("\n"));
		assertThat(REAL_NAMES.matcher(sql).results().map(match -> match.group()).toList()).isEmpty();
		assertThat(Pattern.compile("'[0-9]{6}'").matcher(sql).find()).as("숫자 6자리 종목코드").isFalse();
	}

	private static boolean matchesFrequency(String frequency, int paid) {
		if (frequency == null) {
			return paid == 0;
		}
		return switch (frequency) {
			case "MONTHLY" -> paid >= 10;
			case "QUARTERLY" -> paid >= 3 && paid <= 5;
			case "SEMI_ANNUAL" -> paid == 2;
			case "ANNUAL" -> paid == 1;
			case "NONE" -> paid == 0;
			// 상장 12개월 미만이거나 6~9회
			case "UNDETERMINED" -> true;
			default -> false;
		};
	}

	private LocalDate publishedBaseDate() {
		return jdbc.queryForObject("SELECT published_base_date FROM publish_state WHERE id = 1", LocalDate.class);
	}

	private List<String> dummyEtfsWithout(String table) {
		return jdbc.queryForList("SELECT e.ticker FROM etf e WHERE e.ticker LIKE 'D%' AND NOT EXISTS "
			+ "(SELECT 1 FROM " + table + " t WHERE t.ticker = e.ticker)", String.class);
	}

	private List<String> distinctValues(String column) {
		return jdbc.queryForList("SELECT DISTINCT " + column + " FROM etf WHERE " + DUMMY + " AND " + column
			+ " IS NOT NULL", String.class);
	}

	private Map<String, Integer> countDummyRows() {
		Map<String, Integer> counts = new LinkedHashMap<>();
		PUBLISHED_TABLES.forEach(table -> counts.put(table, count(table, DUMMY)));
		return counts;
	}

	private int count(String from, String where) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + from + " WHERE " + where, Integer.class);
	}
}
