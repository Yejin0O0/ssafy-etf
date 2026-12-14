package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.NavigableMap;
import java.util.TreeMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.etf.etf.MissingReason;

/**
 * 위험 수준 계산 (risk-level.md 1절·4절, Issue #230). 시세는 4-1의 가상 시세처럼 규칙으로 만든 가짜 값이다.
 */
class RiskLevelCalculatorTest {

	/** 계산 기준일 T (가짜 날짜) */
	private static final LocalDate T = LocalDate.of(2099, 6, 5);

	private static final RiskClassification MARKET_STOCK = new RiskClassification(BigDecimal.ONE, false,
		AssetClass.STOCK, false);
	private static final RiskClassification THEME_STOCK = new RiskClassification(BigDecimal.ONE, false,
		AssetClass.STOCK, true);
	private static final RiskClassification BOND = new RiskClassification(BigDecimal.ONE, false, AssetClass.BOND,
		false);

	private final RiskLevelCalculator calculator = new RiskLevelCalculator();

	@ParameterizedTest(name = "{0}: n={3}, σ={4}, {5}단계")
	@CsvSource({
		"A, 0.03, -0.02, 156, 0.1809, 2, STANDARD",
		"B, 0.05, -0.04, 156, 0.3255, 1, STANDARD",
		"C, 0.02, -0.015, 156, 0.1266, 3, STANDARD",
		"D, 0.008, -0.006, 156, 0.0506, 4, STANDARD",
		"E, 0.004, -0.003, 156, 0.0253, 5, STANDARD",
		"F, 0.025, -0.02, 99, 0.1631, 2, SHORT_HISTORY"})
	@DisplayName("risk-level.md 4-1 계산 예와 같은 입력이면 같은 σ·단계·대체 기준이 나온다")
	void matchesWorkedExamples(String etf, double up, double down, int returns, String sigma, int level,
		RiskMethod method) {
		LocalDate listed = returns == 156 ? null : weekDate(returns);
		RiskTarget target = new RiskTarget("993001", listed, etf.equals("D") || etf.equals("E") ? BOND : MARKET_STOCK);

		RiskLevelResult result = calculator.calculate(T, target, history(alternating(returns, up, down)), false);

		assertThat(result.weeksUsed()).isEqualTo(returns);
		assertThat(result.volatility()).isEqualByComparingTo(sigma);
		assertThat(result.riskLevel()).isEqualTo(level);
		assertThat(result.method()).isEqualTo(method);
		assertThat(result.periodStart()).isEqualTo(weekDate(returns));
		assertThat(result.periodEnd()).isEqualTo(T);
	}

	@Test
	@DisplayName("risk-level.md 4-1의 G(주식·테마, 상장 40주)는 자산 분류 대체 기준으로 1단계이고 계산 기간 날짜는 비어 있다")
	void workedExampleG() {
		RiskTarget target = new RiskTarget("993001", weekDate(40), THEME_STOCK);

		RiskLevelResult result = calculator.calculate(T, target, history(alternating(40, 0.05, -0.04)), false);

		assertThat(result.riskLevel()).isEqualTo(1);
		assertThat(result.method()).isEqualTo(RiskMethod.ASSET_CLASS);
		assertThat(result.weeksUsed()).isEqualTo(40);
		assertThat(result.volatility()).isNull();
		assertThat(result.periodStart()).isNull();
	}

	@ParameterizedTest(name = "σ {0} → {1}단계")
	@CsvSource({"0.2500, 2", "0.2501, 1", "0.1500, 3", "0.1000, 4", "0.0500, 5", "0.0050, 6", "0.0051, 5",
		"0.0000, 6"})
	@DisplayName("risk-level.md 4-4 경계값은 더 안전한 쪽 단계에 들어간다")
	void levelBoundaries(String sigma, int level) {
		assertThat(RiskLevelCalculator.levelOf(new BigDecimal(sigma))).isEqualTo(level);
	}

	@ParameterizedTest(name = "주간 수익률 {0}개 → {1}")
	@CsvSource({"156, STANDARD", "155, SHORT_HISTORY", "52, SHORT_HISTORY", "51, ASSET_CLASS", "0, ASSET_CLASS"})
	@DisplayName("주간 수익률이 156개보다 적으면 대체 기준으로 계산된다(risk-level.md 4-4)")
	void shortHistoryCounts(int returns, RiskMethod method) {
		LocalDate listed = returns == 156 ? null : weekDate(returns);

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", listed, MARKET_STOCK),
			history(alternating(returns, 0.03, -0.02)), false);

		assertThat(result.method()).isEqualTo(method);
		assertThat(result.weeksUsed()).isEqualTo(returns);
		assertThat(result.riskLevel()).isNotNull();
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(nullValues = "NULL", value = {
		"레버리지, 2, false, STOCK, false, 1",
		"인버스, -1, false, BOND, false, 1",
		"단기 자금용, 1, true, BOND, false, 5",
		"주식 테마, 1, false, STOCK, true, 1",
		"주식, 1, false, STOCK, false, 2",
		"원자재, 1, false, COMMODITY, false, 2",
		"부동산, 1, false, REAL_ESTATE, false, 2",
		"통화, 1, false, CURRENCY, false, 3",
		"혼합, 1, false, MIXED, false, 3",
		"채권, 1, false, BOND, false, 3",
		"기타, 1, false, OTHER, false, 1",
		"단기 자금용 미확인은 2번 줄을 건너뛴다, 1, NULL, BOND, false, 3",
		"테마 미확인 주식은 더 위험한 쪽, 1, false, STOCK, NULL, 1",
		"추종 배수 미확인, NULL, false, STOCK, false, NULL",
		"자산 유형 미확인, 1, false, NULL, false, NULL"})
	@DisplayName("52개 미만이면 자산 분류 표의 위에서부터 처음 맞는 줄을 쓰고, 판정할 수 없으면 비운다(risk-level.md 1-4)")
	void assetClassTable(String name, BigDecimal yieldMultiple, Boolean shortTermCash, AssetClass assetClass,
		Boolean hasTheme, Integer level) {
		RiskTarget target = new RiskTarget("993001", weekDate(10),
			new RiskClassification(yieldMultiple, shortTermCash, assetClass, hasTheme));

		RiskLevelResult result = calculator.calculate(T, target, history(alternating(10, 0.03, -0.02)), false);

		assertThat(result.riskLevel()).isEqualTo(level);
		assertThat(result.missingReason()).isNull();
	}

	@Test
	@DisplayName("ETFro 분류를 아직 받지 못해 분류가 없으면 자산 분류 대체 기준을 판정할 수 없어 비운다")
	void missingClassificationIsUnknown() {
		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", weekDate(10), null),
			history(alternating(10, 0.03, -0.02)), false);

		assertThat(result.riskLevel()).isNull();
		assertThat(result.method()).isNull();
	}

	@Test
	@DisplayName("휴장일이나 그 ETF만 빠진 날이 끼어도 같은 주간 구간의 이전 실제 종가를 쓰고 그 날짜가 계산 기간에 남는다(4-5)")
	void previousCloseInSameWeekIsUsed() {
		NavigableMap<LocalDate, Long> closes = alternating(156, 0.03, -0.02);
		long last = closes.remove(T);
		closes.put(T.minusDays(2), last);
		long oldest = closes.remove(weekDate(156));
		closes.put(weekDate(156).minusDays(3), oldest);

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", null, MARKET_STOCK),
			history(closes), false);

		assertThat(result.method()).isEqualTo(RiskMethod.STANDARD);
		assertThat(result.volatility()).isEqualByComparingTo("0.1809");
		assertThat(result.periodStart()).isEqualTo(weekDate(156).minusDays(3));
		assertThat(result.periodEnd()).isEqualTo(T.minusDays(2));
	}

	@Test
	@DisplayName("상장 후 주간 구간에 실제 종가가 하나도 없으면 더 오래된 종가로 대신하지 않고 위험 수준이 null(미확인)이다")
	void gapAfterListingIsUnknown() {
		NavigableMap<LocalDate, Long> closes = alternating(156, 0.03, -0.02);
		closes.remove(weekDate(30));

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", weekDate(156), MARKET_STOCK),
			history(closes), false);

		assertThat(result.riskLevel()).isNull();
		assertThat(result.missingReason()).isNull();
		assertThat(result.method()).isNull();
		assertThat(result.knownUnavailable()).isTrue();
	}

	@Test
	@DisplayName("상장 전 구간은 빈 구간으로 보지 않고, 이력이 짧으면 대체 기준을 쓴다")
	void preListingWeeksAreIgnored() {
		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", weekDate(60), MARKET_STOCK),
			history(alternating(60, 0.03, -0.02)), false);

		assertThat(result.method()).isEqualTo(RiskMethod.SHORT_HISTORY);
		assertThat(result.weeksUsed()).isEqualTo(60);
	}

	@Test
	@DisplayName("상장일보다 앞선 날짜의 종가는 쓰지 않는다")
	void closesBeforeListingAreNotUsed() {
		NavigableMap<LocalDate, Long> closes = alternating(156, 0.03, -0.02);

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", weekDate(60), MARKET_STOCK),
			history(closes), false);

		assertThat(result.weeksUsed()).isEqualTo(60);
		assertThat(result.periodStart()).isEqualTo(weekDate(60));
	}

	@Test
	@DisplayName("빈 주간 구간이 계산 기간 밖으로 빠지면 다음 계산에서 다시 위험 수준이 나온다(risk-level.md 1-1)")
	void gapLeavingWindowRecalculates() {
		LocalDate later = T.plusDays(7);
		NavigableMap<LocalDate, Long> closes = alternating(157, 0.03, -0.02, later);
		closes.remove(weekDate(156));
		RiskTarget target = new RiskTarget("993001", weekDate(157, later), MARKET_STOCK);

		assertThat(calculator.calculate(T, target, history(closes), false).riskLevel()).isNull();

		RiskLevelResult next = calculator.calculate(later, target, history(closes), false);
		assertThat(next.riskLevel()).isEqualTo(2);
		assertThat(next.method()).isEqualTo(RiskMethod.STANDARD);
	}

	@Test
	@DisplayName("상장일이 없어도 157개 주간 종가가 모두 있으면 그대로 계산한다")
	void noListedDateWithFullHistory() {
		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", null, MARKET_STOCK),
			new PriceHistory(alternating(156, 0.03, -0.02), weekDate(156), false), false);

		assertThat(result.method()).isEqualTo(RiskMethod.STANDARD);
	}

	@Test
	@DisplayName("상장일이 없고 일부만 있으면, 첫 등장일 앞의 거래일이 모두 관측 가능할 때만 첫 등장일을 상장일 대신 쓴다")
	void noListedDateUsesFirstAppearanceOnlyWhenObservable() {
		NavigableMap<LocalDate, Long> closes = alternating(70, 0.03, -0.02);
		RiskTarget target = new RiskTarget("993001", null, MARKET_STOCK);

		RiskLevelResult observable = calculator.calculate(T, target, new PriceHistory(closes, weekDate(70), true),
			false);
		RiskLevelResult unobservable = calculator.calculate(T, target, new PriceHistory(closes, weekDate(70), false),
			false);

		assertThat(observable.method()).isEqualTo(RiskMethod.SHORT_HISTORY);
		assertThat(observable.weeksUsed()).isEqualTo(70);
		assertThat(unobservable.riskLevel()).isNull();
		assertThat(unobservable.knownUnavailable()).isTrue();
	}

	@Test
	@DisplayName("상장일이 없고 첫 등장일 뒤에 빈 주간 구간이 있으면 신규 상장이어도 미확인이다")
	void noListedDateGapAfterFirstAppearanceIsUnknown() {
		NavigableMap<LocalDate, Long> closes = alternating(70, 0.03, -0.02);
		closes.remove(weekDate(10));

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", null, MARKET_STOCK),
			new PriceHistory(closes, weekDate(70), true), false);

		assertThat(result.riskLevel()).isNull();
	}

	@Test
	@DisplayName("상장일이 없고 첫 등장일이 계산 기간 시작 전이면 신규 상장이 아니라 빈 구간은 미확인이다")
	void noListedDateFirstAppearanceBeforeWindowIsUnknown() {
		NavigableMap<LocalDate, Long> closes = alternating(156, 0.03, -0.02);
		closes.remove(weekDate(100));

		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", null, MARKET_STOCK),
			new PriceHistory(closes, weekDate(156), true), false);

		assertThat(result.riskLevel()).isNull();
	}

	@Test
	@DisplayName("상장일이 계산 기준일보다 뒤면 주간 종가가 없어 미확인(null)이다")
	void listedAfterBaseDateIsUnknown() {
		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", T.plusDays(1), MARKET_STOCK),
			history(new TreeMap<>()), false);

		assertThat(result.riskLevel()).isNull();
	}

	@Test
	@DisplayName("미해결 가격 단위 조정이 확인된 ETF는 위험 수준이 null이고 확인 중(CHECKING)이다")
	void unresolvedAdjustmentIsChecking() {
		RiskLevelResult result = calculator.calculate(T, new RiskTarget("993001", null, MARKET_STOCK),
			history(alternating(156, 0.03, -0.02)), true);

		assertThat(result.riskLevel()).isNull();
		assertThat(result.missingReason()).isEqualTo(MissingReason.CHECKING);
		assertThat(result.knownUnavailable()).isTrue();
	}

	/** T에서 k주 전 날짜 */
	static LocalDate weekDate(int weeks) {
		return weekDate(weeks, T);
	}

	private static LocalDate weekDate(int weeks, LocalDate base) {
		return base.minusDays(7L * weeks);
	}

	private static PriceHistory history(NavigableMap<LocalDate, Long> closes) {
		return new PriceHistory(closes, closes.isEmpty() ? null : closes.firstKey(), false);
	}

	private static NavigableMap<LocalDate, Long> alternating(int returns, double up, double down) {
		return alternating(returns, up, down, T);
	}

	/**
	 * 가장 오래된 주간 종가 10,000원에서 시작해 두 수익률을 번갈아 적용한 주간 종가(risk-level.md 4-1). 원 단위 반올림 오차가 σ 넷째 자리에 닿지 않도록 10만 배 값을 쓴다.
	 */
	static NavigableMap<LocalDate, Long> alternating(int returns, double up, double down, LocalDate base) {
		NavigableMap<LocalDate, Long> closes = new TreeMap<>();
		double price = 1_000_000_000d;
		closes.put(weekDate(returns, base), Math.round(price));
		for (int i = 1; i <= returns; i++) {
			price *= 1 + (i % 2 == 1 ? up : down);
			closes.put(weekDate(returns - i, base), Math.round(price));
		}
		return closes;
	}
}
