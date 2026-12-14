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
 *   <li>검증에서 제외한 종목은 저장하지 않고 {@code batch_failed_item}에 ④로 남긴다. 종목코드를 알 수 없는 행은 개수만 이력의
 *   {@code unidentified_count}와 로그에 남긴다(위험 수준의 관측 가능 판정, Issue #230).</li>
 *   <li>{@code KRX_DAILY}는 저장과 같은 트랜잭션에서 상장폐지를 감지하고 {@code SUCCESS} 이력을 남긴다(Issue #224).</li>
 *   <li>저장·감지·커밋 중 오류가 나면 그 기준일의 변경(시세 행·준비 테이블·실패 종목·감지 결과)은 모두 취소되고 이력은 {@code FAILED}다.</li>
 * </ul>
 * 로그에는 종목코드·종목명·수치를 남기지 않는다(CONTRIBUTING '스크린샷과 데이터').
 */
@Service
public class KrxDailyPriceService {

	private static final Logger log = LoggerFactory.getLogger(KrxDailyPriceService.class);

	static final String COUNT_CHECK_SKIPPED = "90% 검사 불가: 직전 거래일 비교 건수 없음";

	/** {@code KRX_DAILY}는 목록이 충분한지 확인하지 못한 날 상장폐지를 감지하지 않는다(PR #227 리뷰) */
	static final String DETECTION_SKIPPED_UNCHECKED = COUNT_CHECK_SKIPPED + ", 상장폐지 감지 건너뜀";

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
		Outcome outcome = run(context, attempt, baseDate, job);
		if (!outcome.recorded()) {
			context.finish(attempt, outcome.result());
		}
		return outcome.result().status();
	}

	/** @param recorded 이력을 저장 트랜잭션 안에서 이미 끝냈다({@code KRX_DAILY} 성공) */
	private record Outcome(BatchResult result, boolean recorded) {

		static Outcome pending(BatchResult result) {
			return new Outcome(result, false);
		}
	}

	private Outcome run(BatchRunContext context, BatchAttempt attempt, LocalDate baseDate, BatchJob job) {
		List<Map<String, String>> rows;
		try {
			rows = client.fetch(baseDate);
		} catch (KrxCallException e) {
			log.warn("KRX 시세 호출 실패: job={}, baseDate={}, errorType={}, reason={}", job, baseDate, e.errorType(),
				e.getMessage());
			return Outcome.pending(BatchResult.failed(e.errorType(), e.getMessage()));
		}
		LocalDate previous = calendarService.calendar().previousTradingDay(baseDate);
		KrxDayValidation validation = KrxDayValidator.validate(baseDate, rows, mapper.findSuccessTotalCount(previous));
		return switch (validation) {
			case KrxDayValidation.NotReflected notReflected -> {
				log.warn("KRX 시세 미반영: job={}, baseDate={}, reason={}", job, baseDate, notReflected.reason());
				yield Outcome.pending(BatchResult.failed(BatchErrorType.NOT_REFLECTED, notReflected.reason()));
			}
			case KrxDayValidation.Rejected rejected -> {
				log.warn("KRX 시세 검증 실패로 기준일 전체를 저장하지 않는다: job={}, baseDate={}, reason={}", job, baseDate,
					rejected.reason());
				yield Outcome.pending(new BatchResult(BatchStatus.FAILED, rejected.totalCount(), 0,
					rejected.excludedRowCount(), BatchErrorType.VALIDATION, rejected.reason()));
			}
			case KrxDayValidation.Accepted accepted -> save(context, attempt, baseDate, job, accepted);
		};
	}

	private Outcome save(BatchRunContext context, BatchAttempt attempt, LocalDate baseDate, BatchJob job,
		KrxDayValidation.Accepted accepted) {
		String note = !accepted.countCheckSkipped() ? null
			: job == BatchJob.KRX_DAILY ? DETECTION_SKIPPED_UNCHECKED : COUNT_CHECK_SKIPPED;
		BatchResult success = new BatchResult(BatchStatus.SUCCESS, accepted.totalCount(), accepted.rows().size(),
			accepted.excludedRowCount(), null, note, accepted.unidentifiedRowCount());
		KrxDailyPriceWriter.Saved saved;
		DelistingDetector.Detected detected = null;
		try {
			if (job == BatchJob.KRX_DAILY) {
				KrxDailyPriceWriter.Daily daily = writer.saveDaily(context, attempt, baseDate, accepted.rows(),
					accepted.excludedTickers(), !accepted.countCheckSkipped(), success);
				saved = daily.saved();
				detected = daily.detected();
			} else {
				saved = writer.save(job, baseDate, accepted.rows(), accepted.excludedTickers());
			}
		} catch (RuntimeException e) {
			// 예외 메시지·스택에는 DB가 넣은 원본 값(종목코드·종목명·수치)이 있을 수 있어 예외 종류만 남긴다
			// KRX_DAILY는 저장·상장폐지 감지·SUCCESS 기록을 한 트랜잭션에서 커밋하므로 어느 단계인지 가리지 않는다
			String step = job == BatchJob.KRX_DAILY ? "저장·감지" : "저장";
			log.error("KRX 시세 {} 실패, 기준일 변경을 모두 취소했다: job={}, baseDate={}, cause={}", step, job, baseDate,
				e.getClass().getSimpleName());
			return Outcome.pending(new BatchResult(BatchStatus.FAILED, accepted.totalCount(), 0,
				accepted.excludedRowCount(), null, step + " 실패: " + e.getClass().getSimpleName()));
		}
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
		if (detected == null) {
			return Outcome.pending(success);
		}
		if (detected.skipReason() != null) {
			log.warn("상장폐지 감지 건너뜀(세지도 초기화하지도 않는다): baseDate={}, reason={}", baseDate, detected.skipReason());
		} else {
			log.info("상장폐지 감지: baseDate={}, graceStarted={}, graceCleared={}, delisted={}, relisted={}", baseDate,
				detected.graceStartedCount(), detected.graceClearedCount(), detected.delistedCount(),
				detected.relistedCount());
		}
		return new Outcome(success, true);
	}
}
