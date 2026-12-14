package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * KRX 일별 시세를 기준일 하나 단위로 받아 검증하고 저장한다 (data-pipeline.md 일상 수집 1~4단계의 KRX 부분, Issue #215). 공통 실행 잠금 안에서
 * {@link BatchRunContext}로 부르고, 결과는 그 기준일의 {@code KRX_DAILY} 또는 {@code KRX_BACKFILL} 이력에 남긴다.
 * <ul>
 *   <li>①·③ 호출 실패, ② 데이터 미반영, ④ 기준일 전체 검증 실패는 저장하지 않고 {@code FAILED}로 남긴다.</li>
 *   <li>검증에서 제외한 종목은 저장하지 않고 {@code batch_failed_item}에 ④로 남긴다. 종목코드를 알 수 없는 행은 개수만 로그에 남긴다.</li>
 *   <li>저장 중 오류가 나면 그 기준일의 변경은 모두 취소되고 이력은 {@code FAILED}다.</li>
 * </ul>
 * 로그에는 종목코드·종목명·수치를 남기지 않는다(CONTRIBUTING '스크린샷과 데이터').
 */
@Service
public class KrxDailyPriceService {

	private static final Logger log = LoggerFactory.getLogger(KrxDailyPriceService.class);

	static final String COUNT_CHECK_SKIPPED = "90% 검사 불가: 직전 거래일 비교 건수 없음";

	private final KrxDailyPriceClient client;
	private final KrxDailyPriceWriter writer;
	private final KrxDailyPriceMapper mapper;
	private final TradingCalendarService calendarService;

	public KrxDailyPriceService(KrxDailyPriceClient client, KrxDailyPriceWriter writer, KrxDailyPriceMapper mapper,
		TradingCalendarService calendarService) {
		this.client = client;
		this.writer = writer;
		this.mapper = mapper;
		this.calendarService = calendarService;
	}

	/**
	 * @param job {@code KRX_DAILY}(목표 거래일) 또는 {@code KRX_BACKFILL}(누락분 채우기·초기 적재)
	 * @return 이력에 남긴 상태
	 */
	public BatchStatus collect(BatchRunContext context, LocalDate baseDate, BatchJob job) {
		if (job != BatchJob.KRX_DAILY && job != BatchJob.KRX_BACKFILL) {
			throw new IllegalArgumentException("KRX 시세 작업이 아니다: " + job);
		}
		BatchAttempt attempt = context.start(job, baseDate);
		BatchResult result = run(context, baseDate, job);
		context.finish(attempt, result);
		return result.status();
	}

	private BatchResult run(BatchRunContext context, LocalDate baseDate, BatchJob job) {
		List<Map<String, String>> rows;
		try {
			rows = client.fetch(baseDate);
		} catch (KrxCallException e) {
			log.warn("KRX 시세 호출 실패: job={}, baseDate={}, errorType={}, reason={}", job, baseDate, e.errorType(),
				e.getMessage());
			return BatchResult.failed(e.errorType(), e.getMessage());
		}
		LocalDate previous = calendarService.calendar().previousTradingDay(baseDate);
		KrxDayValidation validation = KrxDayValidator.validate(baseDate, rows, mapper.findSuccessTotalCount(previous));
		return switch (validation) {
			case KrxDayValidation.NotReflected notReflected -> {
				log.warn("KRX 시세 미반영: job={}, baseDate={}, reason={}", job, baseDate, notReflected.reason());
				yield BatchResult.failed(BatchErrorType.NOT_REFLECTED, notReflected.reason());
			}
			case KrxDayValidation.Rejected rejected -> {
				log.warn("KRX 시세 검증 실패로 기준일 전체를 저장하지 않는다: job={}, baseDate={}, reason={}", job, baseDate,
					rejected.reason());
				yield new BatchResult(BatchStatus.FAILED, rejected.totalCount(), 0, rejected.excludedRowCount(),
					BatchErrorType.VALIDATION, rejected.reason());
			}
			case KrxDayValidation.Accepted accepted -> save(context, baseDate, job, accepted);
		};
	}

	private BatchResult save(BatchRunContext context, LocalDate baseDate, BatchJob job,
		KrxDayValidation.Accepted accepted) {
		KrxDailyPriceWriter.Saved saved;
		try {
			saved = writer.save(job, baseDate, accepted.rows());
		} catch (RuntimeException e) {
			log.error("KRX 시세 저장 실패, 기준일 변경을 모두 취소했다: job={}, baseDate={}", job, baseDate, e);
			return new BatchResult(BatchStatus.FAILED, accepted.totalCount(), 0, accepted.excludedRowCount(), null,
				"저장 실패: " + e.getClass().getSimpleName());
		}
		accepted.excludedTickers().forEach((ticker, reason) -> context.recordFailedItem(job, baseDate, ticker,
			BatchErrorType.VALIDATION, reason));
		if (accepted.unidentifiedRowCount() > 0) {
			log.warn("종목코드가 없거나 형식이 맞지 않아 제외한 행: job={}, baseDate={}, count={}", job, baseDate,
				accepted.unidentifiedRowCount());
		}
		if (accepted.navNulledCount() > 0) {
			log.warn("NAV가 0 이하이거나 없어 NAV만 비운 종목: job={}, baseDate={}, count={}", job, baseDate,
				accepted.navNulledCount());
		}
		if (accepted.countCheckSkipped()) {
			log.warn("KRX {}: job={}, baseDate={}", COUNT_CHECK_SKIPPED, job, baseDate);
		}
		log.info("KRX 시세 저장: job={}, baseDate={}, saved={}, excludedRows={}, added={}, renamed={}", job, baseDate,
			accepted.rows().size(), accepted.excludedRowCount(), saved.addedCount(), saved.renamedCount());
		return new BatchResult(BatchStatus.SUCCESS, accepted.totalCount(), accepted.rows().size(),
			accepted.excludedRowCount(), null, accepted.countCheckSkipped() ? COUNT_CHECK_SKIPPED : null);
	}
}
