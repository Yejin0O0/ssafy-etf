package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ETFro 종목 응답에서 기본 속성과 분류 원본을 읽는다 (Issue #207, field-mapping.md ETFro 절). 응답은 가짜 값이다.
 */
@ExtendWith(OutputCaptureExtension.class)
class EtfroProductParserTest {

	/** 소수를 double로 읽는 기본 설정. {@link EtfroProductParser#readTree}를 쓰지 않은 경우를 재현한다 */
	private static final JsonMapper DEFAULT_JSON = JsonMapper.builder().build();

	private static EtfroProduct parse(String json) {
		JsonNode node = EtfroProductParser.readTree(json);
		return EtfroProductParser.parse(node);
	}

	@Test
	@DisplayName("기본 속성·기간 수익률·분류 원본·최근 12개월 지급 횟수를 읽는다")
	void readsAllFields() {
		EtfroProduct product = parse("""
			{"code": "900001", "name": "ETFro 쪽 가짜 이름", "isin": "KR7900001000", "provider": "가짜운용",
				"listed_date": "2020-01-02", "index_name": "가짜 지수", "as_of": 20261211,
				"classification": {"asset_path": "주식 > 시장대표 > 시장대표", "market_path": "국내",
				"theme_code": "0101999", "yield_multiple": 1.0},
				"returns_pct": {"1M": 1.5, "3M": -2.25, "1Y": 10.123456, "2Y": 20},
				"distributions": {"ttm_pay_count": 4}}
			""");

		assertThat(product).isEqualTo(new EtfroProduct("KR7900001000", "가짜운용", LocalDate.of(2020, 1, 2), "가짜 지수",
			LocalDate.of(2026, 12, 11), "주식 > 시장대표 > 시장대표", "국내", "0101999", new BigDecimal("1.0"),
			new BigDecimal("1.500000"), new BigDecimal("-2.250000"), new BigDecimal("10.123456"),
			new BigDecimal("20.000000"),
			4, null, null, null));
	}

	@Test
	@DisplayName("키 없음·null·빈 문자열은 null로 읽는다")
	void missingNullAndBlankAreNull() {
		EtfroProduct product = parse("""
			{"isin": "", "provider": null, "listed_date": " ", "as_of": null,
				"classification": {"asset_path": "", "market_path": null, "yield_multiple": ""},
				"returns_pct": {"1M": null, "3M": ""},
				"distributions": {}}
			""");

		assertThat(product).isEqualTo(
			new EtfroProduct(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
				null, null));
	}

	@Test
	@DisplayName("상위 객체(classification·returns_pct·distributions)가 없어도 null로 읽는다")
	void missingParentObjectsAreNull() {
		assertThat(parse("{}")).isEqualTo(
			new EtfroProduct(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
				null, null));
	}

	@Test
	@DisplayName("날짜가 아닌 날짜 값과 숫자가 아닌 숫자 값은 null로 읽는다")
	void invalidDatesAndNumbersAreNull() {
		EtfroProduct product = parse("""
			{"listed_date": "상장일 미정", "as_of": "2026-13-45",
				"classification": {"yield_multiple": "배수"},
				"returns_pct": {"1M": "N/A", "3M": true, "1Y": {"value": 1}},
				"distributions": {"ttm_pay_count": 2.5}}
			""");

		assertThat(product.listedDate()).isNull();
		assertThat(product.asOf()).isNull();
		assertThat(product.yieldMultiple()).isNull();
		assertThat(product.return1m()).isNull();
		assertThat(product.return3m()).isNull();
		assertThat(product.return1y()).isNull();
		assertThat(product.ttmPayCount()).isNull();
	}

	@Test
	@DisplayName("숫자 0은 null이 아니라 0으로 읽는다")
	void zeroIsZero() {
		EtfroProduct product = parse("""
			{"returns_pct": {"1M": 0, "3M": 0.0}, "distributions": {"ttm_pay_count": 0}}
			""");

		assertThat(product.return1m()).isEqualByComparingTo(BigDecimal.ZERO);
		assertThat(product.return3m()).isEqualByComparingTo(BigDecimal.ZERO);
		assertThat(product.ttmPayCount()).isZero();
	}

	@Test
	@DisplayName("따옴표로 감싼 숫자도 숫자로 읽는다")
	void quotedNumbersAreNumbers() {
		EtfroProduct product = parse("""
			{"classification": {"yield_multiple": "-2"}, "returns_pct": {"1M": " 1.25 "},
				"distributions": {"ttm_pay_count": "12"}}
			""");

		assertThat(product.yieldMultiple()).isEqualByComparingTo("-2");
		assertThat(product.return1m()).isEqualByComparingTo("1.25");
		assertThat(product.ttmPayCount()).isEqualTo(12);
	}

	@Test
	@DisplayName("구성 공개 범위(전체 구성종목 수·공개 범위)와 최근 12개월 분배율을 읽는다 (Issue #250)")
	void readsDisclosureAndDistributionRate() {
		EtfroProduct product = parse("""
			{"holdings": {"count": 30, "disclosure": {"policy": " all "}},
				"distributions": {"ttm_distribute_rt_pct": 1.2345678}}
			""");

		assertThat(product.holdingsCount()).isEqualTo(30);
		assertThat(product.holdingsDisclosurePolicy()).isEqualTo("all");
		assertThat(product.distributionRate()).isEqualTo(new BigDecimal("1.234568"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("missingOrInvalidDisclosureAndDistributionRate")
	@DisplayName("구성 공개 범위와 분배율의 키 없음·null·빈 문자열·형식 오류는 null로 읽는다 (Issue #250)")
	void missingOrInvalidDisclosureAndDistributionRateAreNull(String json) {
		EtfroProduct product = parse(json);

		assertThat(product.holdingsCount()).isNull();
		assertThat(product.holdingsDisclosurePolicy()).isNull();
		assertThat(product.distributionRate()).isNull();
	}

	static Stream<String> missingOrInvalidDisclosureAndDistributionRate() {
		return Stream.of("{}", """
			{"holdings": {}, "distributions": {}}""", """
			{"holdings": {"count": null, "disclosure": {"policy": null}},
				"distributions": {"ttm_distribute_rt_pct": null}}""", """
			{"holdings": {"count": "", "disclosure": {"policy": " "}},
				"distributions": {"ttm_distribute_rt_pct": ""}}""", """
			{"holdings": {"count": 2.5, "disclosure": {"policy": 1}},
				"distributions": {"ttm_distribute_rt_pct": "N/A"}}""", """
			{"holdings": {"count": "30개", "disclosure": "all"},
				"distributions": {"ttm_distribute_rt_pct": true}}""");
	}

	@Test
	@DisplayName("50자를 넘는 공개 범위는 경고 로그와 함께, 칼럼 범위를 넘는 분배율은 null로 읽는다 (Issue #250)")
	void outOfColumnRangeDisclosureAndDistributionRateAreNull(CapturedOutput output) {
		EtfroProduct product = parse("{\"holdings\": {\"disclosure\": {\"policy\": \"" + "a".repeat(51)
			+ "\"}}, \"distributions\": {\"ttm_distribute_rt_pct\": 10000}}");

		assertThat(product.holdingsDisclosurePolicy()).isNull();
		assertThat(product.distributionRate()).isNull();
		assertThat(output).contains("구성 공개 범위가 50자를 넘어 미확인으로 둔다").doesNotContain("a".repeat(51));
		assertThat(parse("{\"holdings\": {\"disclosure\": {\"policy\": \"" + "a".repeat(50) + "\"}}}")
			.holdingsDisclosurePolicy()).hasSize(50);
	}

	@Test
	@DisplayName("음수 구성종목 수는 종목 수가 될 수 없어 null로 읽는다 (Issue #250)")
	void negativeHoldingsCountIsNull() {
		assertThat(parse("{\"holdings\": {\"count\": -1}}").holdingsCount()).isNull();
	}

	@Test
	@DisplayName("구성종목 수와 분배율의 숫자 0은 null이 아니라 0으로 읽는다 (Issue #250)")
	void zeroDisclosureCountAndDistributionRateAreZero() {
		EtfroProduct product = parse("""
			{"holdings": {"count": 0}, "distributions": {"ttm_distribute_rt_pct": 0.0}}
			""");

		assertThat(product.holdingsCount()).isZero();
		assertThat(product.distributionRate()).isEqualByComparingTo(BigDecimal.ZERO);
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"20261211", "\"20261211\"", "\"2026-12-11\""})
	@DisplayName("날짜는 8자리 숫자·문자와 yyyy-MM-dd를 읽는다")
	void readsDateFormats(String value) {
		assertThat(parse("{\"as_of\": " + value + "}").asOf()).isEqualTo(LocalDate.of(2026, 12, 11));
	}

	@Test
	@DisplayName("theme_code가 숫자로 오면 앞자리 0이 사라진 다른 값이 되므로 null로 읽는다")
	void numericThemeCodeIsNull() {
		assertThat(parse("{\"classification\": {\"theme_code\": 108001}}").themeCode()).isNull();
	}

	@Test
	@DisplayName("칼럼에 담을 수 없는 길이·범위의 값은 null로 읽는다")
	void outOfColumnRangeIsNull() {
		EtfroProduct product = parse("""
			{"isin": "KR79000010001", "classification": {"theme_code": "01019990000", "yield_multiple": 1000},
				"returns_pct": {"1M": 10000, "3M": "1e9", "1Y": -9999.999999}}
			""");

		assertThat(product.isin()).isNull();
		assertThat(product.themeCode()).isNull();
		assertThat(product.yieldMultiple()).isNull();
		assertThat(product.return1m()).isNull();
		assertThat(product.return3m()).isNull();
		assertThat(product.return1y()).isEqualByComparingTo("-9999.999999");
	}

	@Test
	@DisplayName("소수점으로 온 정수 날짜도 날짜로 읽는다")
	void readsFloatingIntegralDate() {
		assertThat(parse("{\"as_of\": 20261211.0}").asOf()).isEqualTo(LocalDate.of(2026, 12, 11));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"1e2147483647", "1e-2147483647", "1e65"})
	@DisplayName("지수가 아주 큰 숫자 문자열도 예외 없이 null로 읽는다")
	void hugeExponentIsNull(String value) {
		EtfroProduct product = parse("{\"classification\": {\"yield_multiple\": \"" + value
			+ "\"}, \"returns_pct\": {\"1M\": \"" + value + "\"}, \"distributions\": {\"ttm_pay_count\": \"" + value
			+ "\"}, \"as_of\": " + value + "}");

		assertThat(product.yieldMultiple()).isNull();
		assertThat(product.return1m()).isNull();
		assertThat(product.ttmPayCount()).isNull();
		assertThat(product.asOf()).isNull();
	}

	@Test
	@DisplayName("64자를 넘는 숫자 문자열은 null로 읽는다")
	void tooLongNumberTextIsNull() {
		assertThat(parse("{\"returns_pct\": {\"1M\": \"" + "1".repeat(65) + "\"}}").return1m()).isNull();
	}

	@Test
	@DisplayName("추종 배수가 칼럼 소수 둘째 자리에 그대로 담기지 않으면 반올림하지 않고 null로 읽는다")
	void yieldMultipleNeedingRoundingIsNull() {
		assertThat(parse("{\"classification\": {\"yield_multiple\": 1.004}}").yieldMultiple()).isNull();
		assertThat(parse("{\"classification\": {\"yield_multiple\": \"2.000\"}}").yieldMultiple())
			.isEqualByComparingTo("2");
	}

	@Test
	@DisplayName("기간 수익률은 칼럼 소수 여섯째 자리로 반올림해 읽는다")
	void returnIsRoundedToColumnScale() {
		assertThat(parse("{\"returns_pct\": {\"1M\": 1.23456789}}").return1m()).isEqualTo(new BigDecimal("1.234568"));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"\"+10000-01-01\"", "\"0999-12-31\"", "\"09991231\""})
	@DisplayName("MySQL DATE 범위(1000~9999년) 밖의 날짜는 null로 읽는다")
	void dateOutOfColumnRangeIsNull(String value) {
		assertThat(parse("{\"as_of\": " + value + "}").asOf()).isNull();
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"1e2147483648", "-1e2147483648"})
	@DisplayName("지수가 int 범위 끝에 걸리는 숫자 문자열도 예외 없이 null로 읽는다")
	void exponentAtIntBoundaryIsNull(String value) {
		EtfroProduct product = parse("{\"classification\": {\"yield_multiple\": \"" + value
			+ "\"}, \"returns_pct\": {\"1M\": \"" + value + "\"}, \"distributions\": {\"ttm_pay_count\": \"" + value
			+ "\"}, \"as_of\": \"" + value + "\"}");

		assertThat(product.yieldMultiple()).isNull();
		assertThat(product.return1m()).isNull();
		assertThat(product.ttmPayCount()).isNull();
		assertThat(product.asOf()).isNull();
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"1.0000000000000001", "\"1.0000000000000001\""})
	@DisplayName("1과 아주 조금 다른 추종 배수는 JSON 숫자·문자열 모두 1로 읽지 않고 null로 읽는다")
	void nearlyOneYieldMultipleIsNull(String value) {
		assertThat(parse("{\"classification\": {\"yield_multiple\": " + value + "}}").yieldMultiple()).isNull();
	}

	@Test
	@DisplayName("소수를 double로 읽은 트리에서는 추종 배수가 정확한 값인지 알 수 없어 null로 읽고 경고 로그를 남긴다")
	void yieldMultipleFromDoubleTreeIsNull(CapturedOutput output) {
		JsonNode doubleTree = DEFAULT_JSON.readTree("{\"classification\": {\"yield_multiple\": 1.0}}");

		assertThat(EtfroProductParser.parse(doubleTree).yieldMultiple()).isNull();
		assertThat(output).contains("추종 배수가 double로 읽혀 미확인으로 둔다");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"1", "1.0", "-2", "2.00", "\"1\""})
	@DisplayName("정확한 추종 배수는 JSON 숫자·문자열 모두 그 값으로 읽는다")
	void exactYieldMultipleIsRead(String value) {
		assertThat(parse("{\"classification\": {\"yield_multiple\": " + value + "}}").yieldMultiple())
			.isEqualByComparingTo(new BigDecimal(value.replace("\"", "")));
	}

	@Test
	@DisplayName("소수를 double로 읽은 트리에서 무한대가 된 숫자도 예외 없이 null로 읽는다")
	void infiniteDoubleIsNull() {
		JsonNode doubleTree = DEFAULT_JSON.readTree("{\"returns_pct\": {\"1M\": 1e400}, \"as_of\": 1e400}");

		assertThat(EtfroProductParser.parse(doubleTree).return1m()).isNull();
		assertThat(EtfroProductParser.parse(doubleTree).asOf()).isNull();
	}

	@Test
	@DisplayName("BigDecimal로 읽을 수 없는 숫자 토큰이 있어도 응답 전체를 버리지 않고 그 필드만 null로 읽는다")
	void unreadableNumberTokenKeepsOtherFields() {
		EtfroProduct product = parse("""
			{"provider": "가짜운용", "classification": {"yield_multiple": 1},
				"returns_pct": {"1M": 1e2147483648, "3M": 1.25}}
			""");

		assertThat(product.issuer()).isEqualTo("가짜운용");
		assertThat(product.return1m()).isNull();
		assertThat(product.return3m()).isEqualByComparingTo("1.25");
		assertThat(product.yieldMultiple()).isEqualByComparingTo("1");
	}

	@Test
	@DisplayName("BigDecimal로 읽을 수 없는 숫자 토큰 옆의 소수 추종 배수는 자릿수를 잃지 않고 그대로 읽는다")
	void unreadableNumberTokenKeepsDecimalYieldMultiple() {
		EtfroProduct product = parse("""
			{"classification": {"yield_multiple": 1.0}, "returns_pct": {"1M": 1e-2147483648},
				"distributions": {"ttm_pay_count": 1e-2147483648}}
			""");

		assertThat(product.yieldMultiple()).isEqualByComparingTo("1");
		assertThat(product.return1m()).isNull();
		assertThat(product.ttmPayCount()).isNull();
	}

	@Test
	@DisplayName("실제 숫자 0은 0으로 읽는다")
	void realZeroStaysZero() {
		EtfroProduct product = parse("""
			{"returns_pct": {"1M": 0, "3M": 0.0, "1Y": 0e10}, "distributions": {"ttm_pay_count": 0}}
			""");

		assertThat(product.return1m()).isEqualByComparingTo("0");
		assertThat(product.return3m()).isEqualByComparingTo("0");
		assertThat(product.return1y()).isEqualByComparingTo("0");
		assertThat(product.ttmPayCount()).isZero();
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"{\"isin\": ", "{} {}", "[1, 2"})
	@DisplayName("올바르지 않은 JSON은 예외를 던진다")
	void invalidJsonThrows(String body) {
		assertThatException().isThrownBy(() -> EtfroProductParser.readTree(body));
	}

	@Test
	@DisplayName("배열·불리언·중첩 객체를 기본 JsonMapper와 같은 트리로 읽는다")
	void readsSameTreeAsDefaultMapper() {
		String body = """
			{"a": [1, "x", true, false, null, {"b": [2.5]}], "c": {"d": "e"}}
			""";

		assertThat(EtfroProductParser.readTree(body).toString()).isEqualTo(DEFAULT_JSON.readTree(body).toString());
	}
}
