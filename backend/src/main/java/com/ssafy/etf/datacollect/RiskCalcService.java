package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 수집이 끝난 뒤 위험 수준을 계산해 준비 테이블에 쓴다 (data-pipeline.md 위험 수준 계산, risk-level.md 1절, Issue #230). 이력은 그 기준일의
 * {@code RISK_CALC}다. 공통 실행 잠금 안에서 {@link BatchRunContext}로 부른다. 요청 때는 계산하지 않는다.
 * <ul>
 *   <li>대상은 준비 테이블의 상장 종목이다. 상장폐지 종목은 이전 값을 둔다.</li>
 *   <li>KRX 시세 행({@code etf_price_daily})만 쓰고 종가 미갱신으로 유지한 값은 쓰지 않는다.</li>
 *   <li>상장일이 없는 ETF의 신규 상장 판정은 거래일별 관측 가능 여부로 한다. 관측 가능: 그날 {@code KRX_DAILY} 또는 {@code KRX_BACKFILL}이
 *   성공했고, 종목코드를 알 수 없어 제외한 행이 0개이고, 그 종목의 ④ 행이 없다.</li>
 *   <li>결과 전체와 {@code SUCCESS} 이력은 한 트랜잭션이다. 계산이 예외로 끝나면 {@code FAILED}이고 이전 값을 유지하되, 빈 주간 구간·미해결
 *   가격 단위 조정 ETF는 {@code null}로 바꾼다.</li>
 *   <li>미해결 가격 단위 조정을 확인한 기록은 아직 없다. 출처가 생기면 {@link #adjustmentUnresolved}가 그것을 읽는다.</li>
 * </ul>
 * 로그에는 종목코드·종목명·수치를 남기지 않는다(CONTRIBUTING '스크린샷과 데이터').
 */
@Service
public class RiskCalcService {

	private static final Logger log = LoggerFactory.getLogger(RiskCalcService.class);

	/**
	 * 계산 실패 뒤 빈 주간 구간 종목을 비우지 못했을 때 이력에 덧붙이는 사유. 이 경우 준비 테이블에 이전 값이 남았을 수 있다. 공개는
	 * {@code RISK_CALC} 성공이 있어야 하고 다음 성공한 계산이 모든 종목을 다시 쓰므로 남은 값이 공개되지는 않는다(PR #234 리뷰)
	 */
	static final String CLEAR_FAILED = "빈 주간 구간 종목 비우기 실패";

	private final RiskLevelMapper mapper;
	private final RiskLevelCalculator calculator;
	private final RiskLevelWriter writer;
	private final TradingCalendarService calendarService;

	public RiskCalcService(RiskLevelMapper mapper, RiskLevelCalculator calculator, RiskLevelWriter writer,
		TradingCalendarService calendarService) {
		this.mapper = mapper;
		this.calculator = calculator;
		this.writer = writer;
		this.calendarService = calendarService;
	}

	/**
	 * @param baseDate 계산 기준일 T. 그날 수집이 끝난 거래일이다
	 * @return 이력에 남긴 상태
	 */
	public BatchStatus calculate(BatchRunContext context, LocalDate baseDate) {
		BatchAttempt attempt = context.start(BatchJob.RISK_CALC, baseDate);
		Inputs inputs = null;
		try {
			inputs = load(baseDate);
			List<RiskLevelResult> results = new ArrayList<>();
			for (RiskTarget target : inputs.targets()) {
				results.add(calculator.calculate(baseDate, target, inputs.history(target.ticker()),
					adjustmentUnresolved(target.ticker())));
			}
			long withLevel = results.stream().filter(result -> result.riskLevel() != null).count();
			writer.save(context, attempt, baseDate, results,
				BatchResult.success(results.size(), (int)withLevel, results.size() - (int)withLevel));
			logSummary(baseDate, results);
			return BatchStatus.SUCCESS;
		} catch (RuntimeException e) {
			// 예외 메시지·스택에는 DB가 넣은 원본 값이 있을 수 있어 예외 종류만 남긴다
			log.error("위험 수준 계산 실패, 이전 값을 유지한다: baseDate={}, cause={}", baseDate, e.getClass().getSimpleName());
			OptionalInt cleared = clearKnownUnavailable(baseDate, inputs);
			String reason = "계산 실패: " + e.getClass().getSimpleName();
			if (cleared.isEmpty()) {
				reason += ", " + CLEAR_FAILED;
			}
			context.finish(attempt, BatchResult.failed(null, reason));
			return BatchStatus.FAILED;
		}
	}

	/** 미해결 가격 단위 조정이 확인됐는지. 확인 기록을 담을 곳이 아직 없어 늘 거짓이다(Issue #230 후속) */
	private static boolean adjustmentUnresolved(String ticker) {
		return false;
	}

	/**
	 * 계산이 실패해도 빈 주간 구간·미해결 조정 ETF는 이전 값 대신 {@code null}로 둔다(risk-level.md 1-4 아래). 입력을 읽지 못했으면 아무것도
	 * 바꾸지 않는다.
	 *
	 * @return 비운 종목 수. 비우지 못했으면(입력을 읽지 못했거나 저장이 실패) 비어 있다
	 */
	private OptionalInt clearKnownUnavailable(LocalDate baseDate, Inputs inputs) {
		if (inputs == null) {
			return OptionalInt.empty();
		}
		try {
			List<RiskLevelResult> unavailable = inputs.targets().stream()
				.map(target -> RiskLevelCalculator.knownUnavailable(baseDate, target, inputs.history(target.ticker()),
					adjustmentUnresolved(target.ticker())))
				.flatMap(Optional::stream)
				.toList();
			writer.saveUnavailable(baseDate, unavailable);
			log.warn("계산 실패 뒤 빈 주간 구간·미해결 조정 종목만 비웠다: baseDate={}, count={}", baseDate, unavailable.size());
			return OptionalInt.of(unavailable.size());
		} catch (RuntimeException e) {
			log.error("계산 실패 뒤 빈 주간 구간 종목을 비우지 못했다: baseDate={}, cause={}", baseDate,
				e.getClass().getSimpleName());
			return OptionalInt.empty();
		}
	}

	private Inputs load(LocalDate baseDate) {
		LocalDate from = RiskLevelCalculator.windowStart(baseDate);
		List<RiskTarget> targets = mapper.findTargets();
		// 약 3년치 전 종목 종가라 목록으로 모으지 않고 한 행씩 바로 종목별 맵에 넣는다(PR #234 리뷰)
		Map<String, NavigableMap<LocalDate, Long>> closes = new HashMap<>();
		mapper.findCloses(from, baseDate, context -> {
			RiskLevelMapper.DailyClose close = context.getResultObject();
			closes.computeIfAbsent(close.ticker(), ticker -> new TreeMap<>()).put(close.baseDate(), close.close());
		});
		Map<String, LocalDate> firstAppearances = mapper.findFirstAppearances(baseDate).stream()
			.collect(Collectors.toMap(RiskLevelMapper.DailyClose::ticker, RiskLevelMapper.DailyClose::baseDate));
		Set<LocalDate> observable = new HashSet<>(mapper.findObservableDates(from, baseDate));
		Map<String, Set<LocalDate>> excluded = mapper.findValidationExclusions(from, baseDate).stream()
			.collect(Collectors.groupingBy(RiskLevelMapper.DailyClose::ticker,
				Collectors.mapping(RiskLevelMapper.DailyClose::baseDate, Collectors.toSet())));
		List<LocalDate> tradingDays = tradingDays(from, baseDate);
		Function<String, PriceHistory> history = ticker -> {
			LocalDate first = firstAppearances.get(ticker);
			Set<LocalDate> ownExcluded = excluded.getOrDefault(ticker, Set.of());
			boolean observableBefore = first != null && tradingDays.stream()
				.filter(day -> day.isBefore(first))
				.allMatch(day -> observable.contains(day) && !ownExcluded.contains(day));
			return new PriceHistory(closes.getOrDefault(ticker, new TreeMap<>()), first, observableBefore);
		};
		return new Inputs(targets, history);
	}

	private List<LocalDate> tradingDays(LocalDate from, LocalDate to) {
		TradingCalendar calendar = calendarService.calendar();
		return from.datesUntil(to.plusDays(1)).filter(calendar::isTradingDay).toList();
	}

	private static void logSummary(LocalDate baseDate, List<RiskLevelResult> results) {
		Map<Object, Long> byMethod = results.stream()
			.collect(Collectors.groupingBy(result -> Objects.requireNonNullElse((Object)result.method(), "NULL"),
				Collectors.counting()));
		log.info("위험 수준 계산: baseDate={}, total={}, byMethod={}", baseDate, results.size(), byMethod);
	}

	private record Inputs(List<RiskTarget> targets, Function<String, PriceHistory> histories) {

		PriceHistory history(String ticker) {
			return histories.apply(ticker);
		}
	}
}
