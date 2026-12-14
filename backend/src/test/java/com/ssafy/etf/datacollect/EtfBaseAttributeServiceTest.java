package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ETFro 종목 응답을 준비 테이블 기본 속성으로 반영한다 (Issue #207, MVP-L03·L06·D02·D06). 종목코드·이름·응답은 가짜 값이다.
 */
@DbTest
@ExtendWith(OutputCaptureExtension.class)
@Import({EtfBaseAttributeService.class, EtfBaseAttributeServiceTest.Config.class})
class EtfBaseAttributeServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-11T23:30:00Z");
	private static final LocalDate TARGET_DATE = LocalDate.of(2026, 12, 11);
	private static final String TICKER = "900001";
	private static final JsonMapper JSON = JsonMapper.builder().build();

	/** 분류 원본이 모두 있고 KRX·ETFro 지수명이 같은 가짜 응답 */
	private static final String FULL_RESPONSE = """
		{"code": "900001", "name": "ETFro 쪽 가짜 이름", "isin": "KR7900001000", "provider": "가짜운용",
			"listed_date": "2020-01-02", "index_name": "가짜 반도체 지수", "as_of": 20261211,
			"classification": {"asset_path": "주식 > 업종섹터 > 업종테마", "market_path": "해외 > 북미 > 미국",
			"theme_code": "0101999", "yield_multiple": 1},
			"returns_pct": {"1M": 1.5, "3M": -2.25, "1Y": 10.123456, "2Y": 0},
			"distributions": {"ttm_pay_count": 4}}
		""";

	/** 구성 공개 범위와 분배율이 있는 가짜 응답 (Issue #250) */
	private static final String DISCLOSURE_RESPONSE = """
		{"holdings": {"count": 30, "disclosure": {"policy": "all"}},
			"distributions": {"ttm_pay_count": 4, "ttm_distribute_rt_pct": 1.2345678}}
		""";

	@Autowired
	private EtfBaseAttributeService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(NOW);
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("ETFro 응답을 반영하면 준비 테이블 행에 기본 속성·기간 수익률·분류 원본 필드가 저장된다")
	void storesBaseAttributesAndClassificationSource() {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 반도체 지수");

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row).containsEntry("isin", "KR7900001000")
			.containsEntry("issuer", "가짜운용")
			.containsEntry("listed_date", Date.valueOf("2020-01-02"))
			.containsEntry("index_name_etfro", "가짜 반도체 지수")
			.containsEntry("etfro_as_of", Date.valueOf("2026-12-11"))
			.containsEntry("asset_path", "주식 > 업종섹터 > 업종테마")
			.containsEntry("market_path", "해외 > 북미 > 미국")
			.containsEntry("theme_code", "0101999")
			.containsEntry("updated_at", LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
		assertThat((BigDecimal)row.get("yield_multiple")).isEqualByComparingTo("1");
		assertThat((BigDecimal)row.get("return_1m")).isEqualByComparingTo("1.5");
		assertThat((BigDecimal)row.get("return_3m")).isEqualByComparingTo("-2.25");
		assertThat((BigDecimal)row.get("return_1y")).isEqualByComparingTo("10.123456");
		assertThat((BigDecimal)row.get("return_2y")).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("결측·형식 오류는 null로 저장되고, 숫자 0은 0으로 저장된다")
	void missingValuesAreStoredAsNull() {
		insertStaging(TICKER, "가짜 국내주식", null);

		service.apply(TICKER, json("""
			{"isin": "", "provider": null, "listed_date": "미정", "as_of": "2026-13-45",
				"classification": {"yield_multiple": "배수"},
				"returns_pct": {"1M": 0, "3M": "N/A"}}
			"""), TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		for (String column : List.of("isin", "issuer", "listed_date", "index_name_etfro", "etfro_as_of", "asset_path",
			"market_path", "theme_code", "yield_multiple", "return_3m", "return_1y", "return_2y")) {
			assertThat(row.get(column)).as(column).isNull();
		}
		assertThat((BigDecimal)row.get("return_1m")).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("ETFro 응답을 반영하면 구성 공개 범위(전체 구성종목 수·공개 범위)와 분배율이 준비 테이블에 저장된다 (Issue #250)")
	void storesDisclosureAndDistributionRate() {
		insertStaging(TICKER, "가짜 국내주식", null);

		service.apply(TICKER, json(DISCLOSURE_RESPONSE), TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row).containsEntry("holdings_count", 30).containsEntry("holdings_disclosure_policy", "all");
		assertThat((BigDecimal)row.get("distribution_rate")).isEqualByComparingTo("1.234568");
	}

	@Test
	@DisplayName("구성 공개 범위와 분배율의 결측·형식 오류는 null로, 숫자 0은 0으로 저장된다 (Issue #250)")
	void missingDisclosureAndDistributionRateAreStoredAsNull() {
		insertStaging(TICKER, "가짜 국내주식", null);
		insertStaging("900002", "가짜 국내채권", null);

		service.apply(TICKER, json("""
			{"holdings": {"count": 2.5, "disclosure": {"policy": ""}},
				"distributions": {"ttm_distribute_rt_pct": "N/A"}}
			"""), TARGET_DATE);
		service.apply("900002", json("""
			{"holdings": {"count": 0}, "distributions": {"ttm_distribute_rt_pct": 0}}
			"""), TARGET_DATE);

		Map<String, Object> invalid = stagingRow(TICKER);
		for (String column : List.of("holdings_count", "holdings_disclosure_policy", "distribution_rate")) {
			assertThat(invalid.get(column)).as(column).isNull();
		}
		Map<String, Object> zero = stagingRow("900002");
		assertThat(zero).containsEntry("holdings_count", 0).containsEntry("holdings_disclosure_policy", null);
		assertThat((BigDecimal)zero.get("distribution_rate")).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("다음 응답에 구성 공개 범위와 분배율이 없으면 이전 값을 남기지 않고 null로 바뀐다 (Issue #250)")
	void disclosureAndDistributionRateBecomeNullWhenMissingNextTime() {
		insertStaging(TICKER, "가짜 국내주식", null);
		service.apply(TICKER, json(DISCLOSURE_RESPONSE), TARGET_DATE);

		service.apply(TICKER, json("{}"), TARGET_DATE.plusDays(3));

		Map<String, Object> row = stagingRow(TICKER);
		for (String column : List.of("holdings_count", "holdings_disclosure_policy", "distribution_rate")) {
			assertThat(row.get(column)).as(column).isNull();
		}
	}

	@Test
	@DisplayName("분류는 KRX 상품명·기초지수명으로 판정해 저장되고, ETFro 종목명은 쓰지 않는다")
	void classifiesWithKrxNames() {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 배터리 지수");
		insertStaging("900002", "가짜 미국대표", null);

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);
		service.apply("900002", json(FULL_RESPONSE.replace("가짜 반도체 지수", "가짜 대표 지수")
			.replace("ETFro 쪽 가짜 이름", "ETFro 쪽 AI 이름")), TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(row).containsEntry("asset_class", "STOCK")
			.containsEntry("region", "US")
			.containsEntry("is_market_representative", false)
			.containsEntry("is_short_term_cash", false)
			.containsEntry("currency_hedged", true);
		assertThat(themes(TICKER)).containsExactly("반도체", "2차전지");
		assertThat(themes("900002")).isEmpty();
		assertThat(stagingRow("900002")).containsEntry("currency_hedged", false);
	}

	@Test
	@DisplayName("분류 원본이 없으면 분류 값은 미확인(null)이고, 테마는 KRX 상품명으로 판정해 걸리지 않으면 []다")
	void classifiesUnknownWhenSourceMissing() {
		insertStaging(TICKER, "가짜 국내주식", null);

		service.apply(TICKER, json("{}"), TARGET_DATE);

		Map<String, Object> row = stagingRow(TICKER);
		for (String column : List.of("asset_class", "region", "is_market_representative", "is_short_term_cash",
			"currency_hedged", "distribution_frequency")) {
			assertThat(row.get(column)).as(column).isNull();
		}
		assertThat(themes(TICKER)).isEmpty();
	}

	@Test
	@DisplayName("분배 주기는 목표 거래일 기준으로 정하고, 상장 12개월 미만이면 판단 불가다")
	void decidesDistributionFrequencyOnTargetDate() {
		insertStaging(TICKER, "가짜 국내주식", null);
		insertStaging("900002", "가짜 신규", null);

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);
		service.apply("900002", json(FULL_RESPONSE.replace("2020-01-02", "2025-12-12")), TARGET_DATE);

		assertThat(stagingRow(TICKER)).containsEntry("distribution_frequency", "QUARTERLY");
		assertThat(stagingRow("900002")).containsEntry("distribution_frequency", "UNDETERMINED");
	}

	@Test
	@DisplayName("상장일이나 최근 12개월 지급 횟수가 없으면 분배 주기는 정보 미확인(null)이다")
	void distributionFrequencyUnknownWithoutListedDateOrPayCount() {
		insertStaging(TICKER, "가짜 상장일 없음", null);
		insertStaging("900002", "가짜 지급 횟수 없음", null);

		service.apply(TICKER, json(FULL_RESPONSE.replace("\"2020-01-02\"", "null")), TARGET_DATE);
		service.apply("900002", json(FULL_RESPONSE.replace("{\"ttm_pay_count\": 4}", "{}")), TARGET_DATE);

		assertThat(stagingRow(TICKER).get("distribution_frequency")).isNull();
		assertThat(stagingRow("900002").get("distribution_frequency")).isNull();
	}

	@Test
	@DisplayName("KRX 지수명과 ETFro 지수명이 다르면 둘 다 저장되고 경고 로그가 남는다")
	void warnsWhenIndexNamesDiffer(CapturedOutput output) {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 KRX 지수");

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		assertThat(stagingRow(TICKER)).containsEntry("index_name_krx", "가짜 KRX 지수")
			.containsEntry("index_name_etfro", "가짜 반도체 지수");
		assertThat(output).contains("KRX 지수명과 ETFro 지수명이 다르다").contains(TICKER)
			.doesNotContain("가짜 KRX 지수");
	}

	@Test
	@DisplayName("KRX 지수명과 ETFro 지수명이 앞뒤 공백만 다르면 경고 로그가 없다")
	void noWarningWhenIndexNamesMatch(CapturedOutput output) {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 반도체 지수 ");

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		assertThat(output).doesNotContain("KRX 지수명과 ETFro 지수명이 다르다");
	}

	@Test
	@DisplayName("반영해도 공개 테이블 etf는 바뀌지 않는다")
	void doesNotTouchPublishedEtf() {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 반도체 지수");
		jdbc.update(
			"INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, 'LISTED', ?, ?)",
			TICKER, "가짜 미국반도체(H)", LocalDateTime.of(2026, 1, 1, 0, 0), LocalDateTime.of(2026, 1, 1, 0, 0));
		Map<String, Object> before = jdbc.queryForMap("SELECT * FROM etf WHERE ticker = ?", TICKER);

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		assertThat(jdbc.queryForMap("SELECT * FROM etf WHERE ticker = ?", TICKER)).isEqualTo(before);
	}

	@Test
	@DisplayName("이전 규칙으로 저장된 환헤지 여부도 다음 ETFro 반영에서 지금 규칙으로 다시 계산된다")
	void reclassifiesStoredHedgeWithNewRule() {
		insertStaging(TICKER, "가짜 미국지수엔화노출(H)", "가짜 반도체 지수");
		jdbc.update("UPDATE etf_staging SET currency_hedged = TRUE WHERE ticker = ?", TICKER);

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		assertThat(stagingRow(TICKER)).containsEntry("currency_hedged", false);
	}

	@Test
	@DisplayName("같은 응답을 다시 반영해도 결과가 같다")
	void reapplyingSameResponseGivesSameRow() {
		insertStaging(TICKER, "가짜 미국반도체(H)", "가짜 반도체 지수");

		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);
		Map<String, Object> first = stagingRow(TICKER);
		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);

		assertThat(stagingRow(TICKER)).isEqualTo(first);
	}

	@Test
	@DisplayName("준비 테이블에 없는 종목은 행을 만들지 않고 예외를 던진다")
	void failsWhenStagingRowMissing() {
		assertThatExceptionOfType(StagingRowMissingException.class)
			.isThrownBy(() -> service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_staging WHERE ticker = ?", Integer.class, TICKER))
			.isZero();
	}

	@Test
	@DisplayName("KRX 이름이 바뀐 뒤 다시 분류하면 저장된 ETFro 분류 원본과 새 이름으로 분류가 바뀌고 기본 속성은 그대로다")
	void reclassifiesWithStoredSourceAfterKrxNameChange() {
		insertStaging(TICKER, "가짜 미국대표", null);
		service.apply(TICKER, json(FULL_RESPONSE), TARGET_DATE);
		Map<String, Object> before = stagingRow(TICKER);
		jdbc.update("UPDATE etf_staging SET name = ?, index_name_krx = ? WHERE ticker = ?", "가짜 미국반도체(H)", "가짜 배터리 지수",
			TICKER);

		service.reclassify(TICKER);

		Map<String, Object> row = stagingRow(TICKER);
		assertThat(themes(TICKER)).containsExactly("반도체", "2차전지");
		assertThat(row).containsEntry("currency_hedged", true)
			.containsEntry("asset_class", "STOCK")
			.containsEntry("region", "US");
		for (String column : List.of("isin", "issuer", "listed_date", "index_name_etfro", "etfro_as_of", "asset_path",
			"market_path", "theme_code", "yield_multiple", "return_1m", "distribution_frequency")) {
			assertThat(row.get(column)).as(column).isEqualTo(before.get(column));
		}
	}

	@Test
	@DisplayName("ETFro를 한 번도 반영하지 않은 종목을 다시 분류하면 분류 원본이 없어 미확인이고 테마는 KRX 상품명으로 판정한다")
	void reclassifiesWithoutEtfroSource() {
		insertStaging(TICKER, "가짜 2차전지", null);

		service.reclassify(TICKER);

		assertThat(stagingRow(TICKER).get("asset_class")).isNull();
		assertThat(stagingRow(TICKER).get("currency_hedged")).isNull();
		assertThat(themes(TICKER)).containsExactly("2차전지");
	}

	@Test
	@DisplayName("준비 테이블에 없는 종목은 다시 분류하지 않고 예외를 던진다")
	void reclassifyFailsWhenStagingRowMissing() {
		assertThatExceptionOfType(StagingRowMissingException.class).isThrownBy(() -> service.reclassify(TICKER));
	}

	private void insertStaging(String ticker, String name, String indexNameKrx) {
		LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbc.update("INSERT INTO etf_staging (ticker, name, index_name_krx, listing_status, created_at, updated_at) "
			+ "VALUES (?, ?, ?, 'LISTED', ?, ?)", ticker, name, indexNameKrx, createdAt, createdAt);
	}

	private Map<String, Object> stagingRow(String ticker) {
		return jdbc.queryForMap("SELECT * FROM etf_staging WHERE ticker = ?", ticker);
	}

	private List<String> themes(String ticker) {
		String value = jdbc.queryForObject("SELECT themes FROM etf_staging WHERE ticker = ?", String.class, ticker);
		return List.of(JSON.readValue(value, String[].class));
	}

	private static JsonNode json(String value) {
		return EtfroProductParser.readTree(value);
	}
}
