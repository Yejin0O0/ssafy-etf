package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * ETF 하나의 위험 수준을 계산한다 (risk-level.md 1절). DB를 읽지 않고 받은 값만 쓴다.
 * <ul>
 *   <li>주간 종가 {@code P_k}는 구간 {@code (T − 7(k+1)일, T − 7k일]} 안의 가장 최근 실제 종가다(k = 0…156). 상장일보다 앞선 날짜는 쓰지
 *   않고, 상장 전 구간은 세지 않는다.</li>
 *   <li>상장 후 구간에 실제 종가가 없으면 더 오래된 종가로 대신하지 않고 비운다(미확인).</li>
 *   <li>상장일이 없으면 157개가 모두 있을 때 그대로 계산하고, 일부만 있으면 첫 등장일 앞의 계산 기간 안 거래일이 모두 관측 가능할 때만 첫
 *   등장일을 상장일 대신 쓴다. 그렇지 않으면 미확인이다.</li>
 *   <li>σ = 표본표준편차(r) × √52를 넷째 자리에서 HALF_UP으로 반올림해 6단계로 바꾼다. 경계값은 더 안전한 쪽이다.</li>
 *   <li>수익률이 156개면 표준, 52~155개면 있는 수익률로 계산한 대체 기준, 52개 미만이면 자산 분류 표다.</li>
 * </ul>
 * 계산 작업 실패를 흉내 내는 테스트가 감싸 쓸 수 있도록 빈으로 둔다.
 */
@Component
public class RiskLevelCalculator {

	/** 주간 수익률 최대 개수(3년) */
	static final int MAX_RETURNS = 156;
	/** 주간 수익률로 계산하는 최소 개수 */
	static final int MIN_RETURNS_FOR_VOLATILITY = 52;
	/** 계산 기간 일수. 157개 주간 구간이 덮는 {@code (T − 1,099일, T]} */
	static final int WINDOW_DAYS = 7 * (MAX_RETURNS + 1);

	private static final int WEEKS_PER_YEAR = 52;
	private static final MathContext MATH = MathContext.DECIMAL64;

	/** 단계별 σ 하한(초과). 1단계부터 */
	private static final List<Map.Entry<BigDecimal, Integer>> LEVEL_BOUNDS = List.of(
		Map.entry(new BigDecimal("0.2500"), 1),
		Map.entry(new BigDecimal("0.1500"), 2),
		Map.entry(new BigDecimal("0.1000"), 3),
		Map.entry(new BigDecimal("0.0500"), 4),
		Map.entry(new BigDecimal("0.0050"), 5));

	/** 계산 기간의 첫날 {@code T − 1,098일} */
	static LocalDate windowStart(LocalDate baseDate) {
		return baseDate.minusDays(WINDOW_DAYS - 1L);
	}

	/**
	 * @param baseDate 계산 기준일 T
	 * @param adjustmentUnresolved 미해결 가격 단위 조정이 확인됐다
	 */
	public RiskLevelResult calculate(LocalDate baseDate, RiskTarget target, PriceHistory history,
		boolean adjustmentUnresolved) {
		Resolved resolved = resolve(baseDate, target, history, adjustmentUnresolved);
		if (resolved.unavailable() != null) {
			return resolved.unavailable();
		}
		String ticker = target.ticker();
		List<WeeklyClose> closes = resolved.closes();
		int returns = Math.max(closes.size() - 1, 0);
		if (returns < MIN_RETURNS_FOR_VOLATILITY) {
			Integer level = assetClassLevel(target.classification());
			return new RiskLevelResult(ticker, level, null, level == null ? null : RiskMethod.ASSET_CLASS, returns,
				null, null, null, false);
		}
		BigDecimal sigma = volatility(closes);
		RiskMethod method = returns >= MAX_RETURNS ? RiskMethod.STANDARD : RiskMethod.SHORT_HISTORY;
		return new RiskLevelResult(ticker, levelOf(sigma), sigma, method, returns, closes.getLast().date(),
			closes.getFirst().date(), null, false);
	}

	/**
	 * 상장 후 빈 주간 구간이나 미해결 가격 단위 조정 때문에 계산하지 않는 ETF면 그 결과를 돌려준다. 계산 작업이 실패해도 이 ETF는 이전 값 대신
	 * {@code null}로 둔다(risk-level.md 1-4 아래). 실패한 작업 뒤에도 쓸 수 있게 빈을 거치지 않는다.
	 */
	static Optional<RiskLevelResult> knownUnavailable(LocalDate baseDate, RiskTarget target, PriceHistory history,
		boolean adjustmentUnresolved) {
		return Optional.ofNullable(resolve(baseDate, target, history, adjustmentUnresolved).unavailable());
	}

	private static Resolved resolve(LocalDate baseDate, RiskTarget target, PriceHistory history,
		boolean adjustmentUnresolved) {
		String ticker = target.ticker();
		if (adjustmentUnresolved) {
			return Resolved.unavailable(RiskLevelResult.adjustmentUnresolved(ticker));
		}
		if (target.listedDate() != null && target.listedDate().isAfter(baseDate)) {
			// 상장 전이라 주간 종가가 하나도 없다
			return Resolved.unavailable(RiskLevelResult.missingWeek(ticker));
		}
		Weekly weekly = weeklyCloses(baseDate, history.closes(), target.listedDate());
		if (weekly.missingWeek() && target.listedDate() == null) {
			if (!isNewListing(baseDate, history)) {
				return Resolved.unavailable(RiskLevelResult.missingWeek(ticker));
			}
			weekly = weeklyCloses(baseDate, history.closes(), history.firstAppearance());
		}
		if (weekly.missingWeek()) {
			return Resolved.unavailable(RiskLevelResult.missingWeek(ticker));
		}
		return new Resolved(weekly.closes(), null);
	}

	/** 첫 등장일이 계산 기간 안에 있고 그 앞의 거래일이 모두 관측 가능하면 신규 상장이다 */
	private static boolean isNewListing(LocalDate baseDate, PriceHistory history) {
		LocalDate first = history.firstAppearance();
		return first != null && first.isAfter(windowStart(baseDate)) && history.observableBeforeFirstAppearance();
	}

	/** σ를 6단계로 바꾼다. 경계값은 더 안전한 쪽 단계다 */
	static int levelOf(BigDecimal sigma) {
		for (Map.Entry<BigDecimal, Integer> bound : LEVEL_BOUNDS) {
			if (sigma.compareTo(bound.getKey()) > 0) {
				return bound.getValue();
			}
		}
		return 6;
	}

	/**
	 * 주간 종가를 최근 것부터 모은다. 상장 후 구간에 실제 종가가 없으면 거기서 멈추고 빈 구간으로 표시한다.
	 *
	 * @param listedDate 상장일(또는 그 대신 쓰는 첫 등장일). {@code null}이면 상장 전 구간을 구분하지 않는다
	 */
	private static Weekly weeklyCloses(LocalDate baseDate, NavigableMap<LocalDate, Long> closes,
		LocalDate listedDate) {
		List<WeeklyClose> weekly = new ArrayList<>();
		for (int k = 0; k <= MAX_RETURNS; k++) {
			LocalDate end = baseDate.minusDays(7L * k);
			if (listedDate != null && end.isBefore(listedDate)) {
				break;
			}
			LocalDate from = end.minusDays(6);
			if (listedDate != null && listedDate.isAfter(from)) {
				from = listedDate;
			}
			Map.Entry<LocalDate, Long> close = closes.floorEntry(end);
			if (close == null || close.getKey().isBefore(from)) {
				return new Weekly(weekly, true);
			}
			weekly.add(new WeeklyClose(close.getKey(), close.getValue()));
		}
		return new Weekly(weekly, false);
	}

	/** σ = 표본표준편차(r) × √52, 넷째 자리 HALF_UP. 비율이라 BigDecimal로 계산한다(BE 컨벤션) */
	private static BigDecimal volatility(List<WeeklyClose> closes) {
		int count = closes.size() - 1;
		List<BigDecimal> returns = new ArrayList<>(count);
		BigDecimal sum = BigDecimal.ZERO;
		for (int k = 0; k < count; k++) {
			BigDecimal weeklyReturn = BigDecimal.valueOf(closes.get(k).close())
				.divide(BigDecimal.valueOf(closes.get(k + 1).close()), MATH)
				.subtract(BigDecimal.ONE);
			returns.add(weeklyReturn);
			sum = sum.add(weeklyReturn);
		}
		BigDecimal mean = sum.divide(BigDecimal.valueOf(count), MATH);
		BigDecimal squares = BigDecimal.ZERO;
		for (BigDecimal weeklyReturn : returns) {
			BigDecimal deviation = weeklyReturn.subtract(mean);
			squares = squares.add(deviation.multiply(deviation, MATH));
		}
		BigDecimal variance = squares.divide(BigDecimal.valueOf(count - 1L), MATH);
		BigDecimal sigma = variance.sqrt(MATH).multiply(BigDecimal.valueOf(WEEKS_PER_YEAR).sqrt(MATH), MATH);
		return sigma.setScale(4, RoundingMode.HALF_UP);
	}

	/** 자산 분류 표(risk-level.md 1-4). 위에서부터 처음 맞는 줄이고, 판정할 수 없으면 {@code null} */
	private static Integer assetClassLevel(RiskClassification classification) {
		// KRX로만 추가되고 ETFro 분류를 아직 받지 못한 종목은 분류 칼럼이 모두 비어 분류 자체가 없다(PR #234 리뷰)
		if (classification == null || classification.yieldMultiple() == null) {
			return null;
		}
		if (classification.yieldMultiple().compareTo(BigDecimal.ONE) != 0) {
			return 1;
		}
		if (Boolean.TRUE.equals(classification.shortTermCash())) {
			return 5;
		}
		AssetClass assetClass = classification.assetClass();
		if (assetClass == null) {
			return null;
		}
		return switch (assetClass) {
			// 테마 값이 없으면 모르는 경우라 더 위험한 쪽으로 둔다
			case STOCK -> Boolean.FALSE.equals(classification.hasTheme()) ? 2 : 1;
			case COMMODITY, REAL_ESTATE -> 2;
			case CURRENCY, MIXED, BOND -> 3;
			case OTHER -> 1;
		};
	}

	private record WeeklyClose(LocalDate date, long close) {
	}

	/** 계산할 주간 종가, 또는 계산하지 않는 결과 */
	private record Resolved(List<WeeklyClose> closes, RiskLevelResult unavailable) {

		static Resolved unavailable(RiskLevelResult result) {
			return new Resolved(List.of(), result);
		}
	}

	/** @param closes 최근 주간 종가부터 */
	private record Weekly(List<WeeklyClose> closes, boolean missingWeek) {
	}
}
