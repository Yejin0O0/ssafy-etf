package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.regex.Pattern;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 작업 하나의 기준일별 상태 (Issue #240). 수집 이력({@code batch_run_log}) 한 행이고, 행이 없으면 {@code WAITING}이다. 건수·상태·사유만 담고
 * 종목명·수치는 담지 않는다.
 */
@Schema(description = "작업 하나의 기준일별 상태. 이력이 없으면 status가 WAITING이고 나머지는 null이다")
public record BatchJobStatusResponse(
	@Schema(description = "작업", example = "KRX_DAILY") BatchJob job,
	@Schema(description = BASE_DATE, example = "2026-12-11") LocalDate baseDate,
	@Schema(description = STATUS, example = "SUCCESS") BatchJobState status,
	@Schema(description = ERROR_TYPE, example = "NOT_REFLECTED", nullable = true) BatchErrorType errorType,
	@Schema(description = ERROR_MESSAGE, example = "KRX 오류 응답 status=503", nullable = true) String errorMessage,
	@Schema(description = "대상 건수. 세지 못했으면 null", example = "100", nullable = true) Integer totalCount,
	@Schema(description = "성공 건수. 세지 못했으면 null", example = "99", nullable = true) Integer successCount,
	@Schema(description = "실패 건수. 세지 못했으면 null", example = "1", nullable = true) Integer failCount,
	@Schema(description = RETRY_COUNT, example = "0", nullable = true) Integer retryCount,
	@Schema(description = STARTED_AT, example = "2026-12-14T08:30:00+09:00", nullable = true) OffsetDateTime startedAt,
	@Schema(description = FINISHED_AT, example = FINISHED_EXAMPLE, nullable = true) OffsetDateTime finishedAt) {

	private static final String BASE_DATE = "기준일. 초기 적재는 적재 시작일";
	private static final String STATUS = "WAITING(기록 없음), RUNNING, SUCCESS, PARTIAL, FAILED";
	private static final String ERROR_TYPE = "실패 유형(재시도 표의 ①~⑤). 없거나 표에 없는 중단이면 null";
	private static final String ERROR_MESSAGE = "실패 사유(건수·상태·사유 유형만, 종목명·수치 없음). 없으면 null";
	private static final String RETRY_COUNT = "같은 행을 다시 시작한 횟수. 기록이 없으면 null";
	private static final String STARTED_AT = "시작 시각(한국 시각). 기록이 없으면 null";
	private static final String FINISHED_EXAMPLE = "2026-12-14T08:35:00+09:00";
	private static final String FINISHED_AT = "종료 시각(한국 시각). 실행 중이거나 기록이 없으면 null";

	// 이전 버전은 예외 원문도 같은 열에 저장했다. 고정 사유와 형식이 제한된 값만 응답한다.
	private static final Set<String> PUBLIC_REASONS = Set.of(
		BatchRunLogService.SERVER_SHUTDOWN_REASON, InitialLoadService.NO_HOLIDAY,
		KrxDailyPriceService.DETECTION_SKIPPED_UNCHECKED, KrxDailyPriceClient.AUTH_KEY_MISSING,
		KrxDailyPriceClient.UNREADABLE_RESPONSE, KrxDailyPriceClient.NULL_RESPONSE_ROW,
		KrxDailyPriceClient.RETRY_INTERRUPTED, KrxDayValidator.NO_ROWS, KrxDayValidator.BASE_DATE_MISSING,
		KrxDayValidator.BASE_DATE_MISMATCH, KrxDayValidator.ROW_COUNT_TOO_LOW, KrxDayValidator.TOO_MANY_EXCLUDED_ROWS);
	private static final Pattern KRX_HTTP_REASON = Pattern.compile("KRX 오류 응답 status=[45][0-9]{2}");
	private static final Pattern ETFRO_HTTP_REASON = Pattern.compile("ETFro 응답 상태 [45][0-9]{2}");

	static BatchJobStatusResponse of(BatchJob job, LocalDate baseDate, BatchRunLog runLog) {
		if (runLog == null) {
			return new BatchJobStatusResponse(job, baseDate, BatchJobState.WAITING, null, null, null, null, null, null,
				null, null);
		}
		return new BatchJobStatusResponse(job, baseDate, BatchJobState.of(runLog.status()), runLog.errorType(),
			publicReason(runLog), runLog.totalCount(), runLog.successCount(), runLog.failCount(), runLog.retryCount(),
			korea(runLog.startedAt()), korea(runLog.finishedAt()));
	}

	private static String publicReason(BatchRunLog runLog) {
		String reason = runLog.errorMessage();
		if (reason == null) {
			return null;
		}
		if (PUBLIC_REASONS.contains(reason)
			|| (runLog.jobName() == BatchJob.KRX_DAILY && KRX_HTTP_REASON.matcher(reason).matches())
			|| (runLog.jobName() == BatchJob.ETFRO_DAILY && ETFRO_HTTP_REASON.matcher(reason).matches())) {
			return reason;
		}
		return switch (runLog.status()) {
			case FAILED -> "작업 실패";
			case PARTIAL -> "작업 부분 실패";
			case RUNNING, SUCCESS -> null;
		};
	}

	/** 이력의 시각은 UTC 벽시계 값이다(data-pipeline.md 시간대) */
	private static OffsetDateTime korea(LocalDateTime utc) {
		return utc == null ? null : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(TradingCalendar.KOREA)
			.toOffsetDateTime();
	}
}
