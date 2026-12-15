package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 수집 이력 SQL을 실제 테이블로 확인한다 (data-pipeline.md 수집 이력·시간대, Issue #179).
 */
@DbTest
class BatchRunLogMapperTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final LocalDateTime FIRST = LocalDateTime.of(2026, 12, 4, 23, 30);
	private static final LocalDateTime SECOND = LocalDateTime.of(2026, 12, 5, 0, 30);

	@Autowired
	private BatchRunLogMapper mapper;
	@Autowired
	private BatchFailedItemMapper failedItemMapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("작업을 시작하면 RUNNING 이력이 시작 시각과 heartbeat로 남는다")
	void startRecordsRunning() {
		mapper.start(BatchJob.KRX_DAILY, BASE_DATE, FIRST);

		BatchRunLog log = mapper.find(BatchJob.KRX_DAILY, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.RUNNING);
		assertThat(log.startedAt()).isEqualTo(FIRST);
		assertThat(log.heartbeatAt()).isEqualTo(FIRST);
		assertThat(log.finishedAt()).isNull();
		assertThat(log.retryCount()).isZero();
	}

	@Test
	@DisplayName("시각은 JDBC 연결 시간대와 무관하게 UTC 벽시계 값으로 DB 칼럼에 저장된다")
	void storesUtcWallClock() {
		BatchRunLogService service = new BatchRunLogService(mapper, failedItemMapper,
			new MutableClock(Instant.parse("2026-12-04T23:30:00Z")));

		service.start(BatchJob.KRX_DAILY, BASE_DATE);

		assertThat(jdbc.queryForObject("""
			SELECT DATE_FORMAT(started_at, '%Y-%m-%d %H:%i:%s') FROM batch_run_log
			WHERE job_name = 'KRX_DAILY' AND base_date = '2026-12-04'
			""", String.class)).isEqualTo("2026-12-04 23:30:00");
	}

	@Test
	@DisplayName("같은 작업·기준일로 다시 실행하면 이력 행이 하나로 유지되고 상태·건수가 갱신된다")
	void rerunUpdatesSameRow() {
		BatchAttempt first = start(BatchJob.ETFRO_DAILY, FIRST);
		mapper.finish(first,
			new BatchResult(BatchStatus.PARTIAL, 100, 90, 10, BatchErrorType.PARTIAL_FAILURE, "실패 종목 1% 초과"),
			FIRST.plusMinutes(1));

		BatchAttempt second = start(BatchJob.ETFRO_DAILY, SECOND);
		mapper.finish(second, BatchResult.success(100, 100, 0), SECOND.plusMinutes(1));

		assertThat(jdbc.queryForObject(
			"SELECT COUNT(*) FROM batch_run_log WHERE job_name = 'ETFRO_DAILY' AND base_date = '2026-12-04'",
			Integer.class)).isOne();
		BatchRunLog log = mapper.find(BatchJob.ETFRO_DAILY, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(log.totalCount()).isEqualTo(100);
		assertThat(log.successCount()).isEqualTo(100);
		assertThat(log.failCount()).isZero();
		assertThat(log.errorType()).isNull();
		assertThat(log.errorMessage()).isNull();
		assertThat(log.retryCount()).isOne();
		assertThat(log.startedAt()).isEqualTo(SECOND);
		assertThat(log.finishedAt()).isEqualTo(SECOND.plusMinutes(1));
	}

	@Test
	@DisplayName("종목코드를 알 수 없어 제외한 행 수를 따로 남기고, 다시 시작하면 지운다")
	void storesUnidentifiedCountAndClearsOnRestart() {
		BatchAttempt first = start(BatchJob.KRX_BACKFILL, FIRST);
		mapper.finish(first, new BatchResult(BatchStatus.SUCCESS, 100, 97, 3, null, null, 2), FIRST.plusMinutes(1));

		assertThat(mapper.find(BatchJob.KRX_BACKFILL, BASE_DATE).unidentifiedCount()).isEqualTo(2);

		start(BatchJob.KRX_BACKFILL, SECOND);

		assertThat(mapper.find(BatchJob.KRX_BACKFILL, BASE_DATE).unidentifiedCount()).isNull();
	}

	@Test
	@DisplayName("다시 시작하면 이전 실행의 건수·사유·종료 시각을 지운다")
	void restartClearsPreviousResult() {
		BatchAttempt first = start(BatchJob.RISK_CALC, FIRST);
		mapper.finish(first, BatchResult.failed(null, "계산 오류"), FIRST.plusMinutes(1));

		start(BatchJob.RISK_CALC, SECOND);

		BatchRunLog log = mapper.find(BatchJob.RISK_CALC, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.RUNNING);
		assertThat(log.totalCount()).isNull();
		assertThat(log.errorMessage()).isNull();
		assertThat(log.finishedAt()).isNull();
	}

	@Test
	@DisplayName("이미 끝난 이력에 이번 시도로 시작하지 않은 종료를 부르면 바뀌는 행이 없고 이전 이력이 유지된다")
	void finishWithoutOwnRunningRowKeepsHistory() {
		BatchAttempt done = start(BatchJob.KRX_DAILY, FIRST);
		mapper.finish(done, BatchResult.success(10, 10, 0), FIRST.plusMinutes(1));

		int updated = mapper.finish(new BatchAttempt(BatchJob.KRX_DAILY, BASE_DATE, SECOND),
			BatchResult.failed(BatchErrorType.AUTH_REQUEST, "덮으면 안 됨"), SECOND);
		int again = mapper.finish(done, BatchResult.failed(BatchErrorType.AUTH_REQUEST, "덮으면 안 됨"), SECOND);

		assertThat(updated).isZero();
		assertThat(again).isZero();
		BatchRunLog log = mapper.find(BatchJob.KRX_DAILY, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(log.errorMessage()).isNull();
	}

	@Test
	@DisplayName("heartbeat는 그 시도가 시작한 RUNNING 이력만 갱신한다")
	void heartbeatTouchesOnlyOwnRunningRow() {
		BatchAttempt mine = start(BatchJob.KRX_DAILY, FIRST);
		start(BatchJob.ETFRO_DAILY, FIRST);
		BatchAttempt finished = start(BatchJob.KRX_BACKFILL, FIRST);
		mapper.finish(finished, BatchResult.success(10, 10, 0), FIRST);

		mapper.touchHeartbeat(mine, SECOND);
		mapper.touchHeartbeat(finished, SECOND);

		assertThat(mapper.find(BatchJob.KRX_DAILY, BASE_DATE).heartbeatAt()).isEqualTo(SECOND);
		assertThat(mapper.find(BatchJob.ETFRO_DAILY, BASE_DATE).heartbeatAt()).isEqualTo(FIRST);
		assertThat(mapper.find(BatchJob.KRX_BACKFILL, BASE_DATE).heartbeatAt()).isEqualTo(FIRST);
	}

	@Test
	@DisplayName("같은 키를 다시 시작하면 이전 시도의 heartbeat·실패 기록은 새 행에 닿지 않는다")
	void previousAttemptDoesNotTouchRestartedRow() {
		BatchAttempt previous = start(BatchJob.RISK_CALC, FIRST);
		start(BatchJob.RISK_CALC, SECOND);

		assertThat(mapper.touchHeartbeat(previous, SECOND.plusMinutes(1))).isZero();
		assertThat(mapper.fail(previous, "이전 시도 예외", SECOND.plusMinutes(1))).isZero();

		BatchRunLog log = mapper.find(BatchJob.RISK_CALC, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.RUNNING);
		assertThat(log.heartbeatAt()).isEqualTo(SECOND);
	}

	@Test
	@DisplayName("예외 기록은 그 시도의 RUNNING 이력만 FAILED로 바꾼다")
	void failMarksOnlyOwnRunningRow() {
		BatchAttempt mine = start(BatchJob.RISK_CALC, FIRST);
		start(BatchJob.KRX_DAILY, FIRST);

		mapper.fail(mine, "계산 오류", SECOND);

		BatchRunLog failed = mapper.find(BatchJob.RISK_CALC, BASE_DATE);
		assertThat(failed.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(failed.errorMessage()).isEqualTo("계산 오류");
		assertThat(failed.finishedAt()).isEqualTo(SECOND);
		assertThat(mapper.find(BatchJob.KRX_DAILY, BASE_DATE).status()).isEqualTo(BatchStatus.RUNNING);
	}

	@Test
	@DisplayName("서버 시작 복구는 남은 RUNNING 이력을 모두 FAILED와 사유로 바꾸고 끝난 이력은 그대로 둔다")
	void failAllRunningMarksOnlyRunning() {
		start(BatchJob.KRX_DAILY, FIRST);
		BatchAttempt published = start(BatchJob.DAILY_PUBLISH, FIRST);
		mapper.finish(published, BatchResult.success(1, 1, 0), FIRST);

		mapper.failAllRunning("서버 종료로 중단", SECOND);

		BatchRunLog interrupted = mapper.find(BatchJob.KRX_DAILY, BASE_DATE);
		assertThat(interrupted.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(interrupted.errorMessage()).isEqualTo("서버 종료로 중단");
		assertThat(interrupted.finishedAt()).isEqualTo(SECOND);
		assertThat(mapper.find(BatchJob.DAILY_PUBLISH, BASE_DATE).status()).isEqualTo(BatchStatus.SUCCESS);
	}

	@Test
	@DisplayName("기간 안에 ③으로 FAILED인 KRX_DAILY·KRX_BACKFILL 이력이 있는지 본다")
	void findsKrxAuthFailureBetween() {
		LocalDate from = BASE_DATE.minusDays(10);
		failed(BatchJob.KRX_BACKFILL, from.minusDays(1), BatchErrorType.AUTH_REQUEST);
		failed(BatchJob.ETFRO_DAILY, BASE_DATE, BatchErrorType.AUTH_REQUEST);
		failed(BatchJob.KRX_DAILY, BASE_DATE, BatchErrorType.NOT_REFLECTED);

		assertThat(mapper.existsKrxAuthFailureBetween(from, BASE_DATE)).isFalse();

		failed(BatchJob.KRX_BACKFILL, from, BatchErrorType.AUTH_REQUEST);

		assertThat(mapper.existsKrxAuthFailureBetween(from, BASE_DATE)).isTrue();
	}

	@Test
	@DisplayName("③ 이력이 다시 받아 SUCCESS로 바뀌면 더 보지 않는다")
	void ignoresKrxAuthFailureAfterSuccess() {
		BatchAttempt attempt = start(BatchJob.KRX_DAILY, FIRST);
		mapper.finish(attempt, BatchResult.failed(BatchErrorType.AUTH_REQUEST, "인증 오류"), FIRST.plusMinutes(1));
		BatchAttempt retry = start(BatchJob.KRX_DAILY, SECOND);
		mapper.finish(retry, BatchResult.success(10, 10, 0), SECOND.plusMinutes(1));

		assertThat(mapper.existsKrxAuthFailureBetween(BASE_DATE, BASE_DATE)).isFalse();
	}

	@Test
	@DisplayName("③으로 남은 KRX_DAILY 날짜의 시세를 누락분 채우기가 SUCCESS로 받았으면 더 보지 않는다")
	void ignoresKrxAuthFailureRecoveredByBackfill() {
		failed(BatchJob.KRX_DAILY, BASE_DATE, BatchErrorType.AUTH_REQUEST);
		BatchAttempt backfill = new BatchAttempt(BatchJob.KRX_BACKFILL, BASE_DATE, SECOND);
		mapper.start(BatchJob.KRX_BACKFILL, BASE_DATE, SECOND);
		mapper.finish(backfill, BatchResult.success(10, 10, 0), SECOND.plusMinutes(1));

		assertThat(mapper.existsKrxAuthFailureBetween(BASE_DATE, BASE_DATE)).isFalse();
	}

	@Test
	@DisplayName("같은 날짜의 KRX SUCCESS가 ③ 실패보다 먼저였으면 복구로 보지 않는다")
	void keepsKrxAuthFailureAfterEarlierSuccess() {
		mapper.start(BatchJob.KRX_BACKFILL, BASE_DATE, FIRST);
		mapper.finish(new BatchAttempt(BatchJob.KRX_BACKFILL, BASE_DATE, FIRST), BatchResult.success(10, 10, 0),
			FIRST.plusMinutes(1));
		mapper.start(BatchJob.KRX_DAILY, BASE_DATE, SECOND);
		mapper.finish(new BatchAttempt(BatchJob.KRX_DAILY, BASE_DATE, SECOND),
			BatchResult.failed(BatchErrorType.AUTH_REQUEST, "인증 오류"), SECOND.plusMinutes(1));

		assertThat(mapper.existsKrxAuthFailureBetween(BASE_DATE, BASE_DATE)).isTrue();
	}

	@Test
	@DisplayName("③ 실패 뒤에 다른 날짜의 KRX가 SUCCESS면 키가 복구된 것으로 보고 더 보지 않는다")
	void ignoresKrxAuthFailureAfterLaterSuccessOnOtherDate() {
		failed(BatchJob.KRX_DAILY, BASE_DATE, BatchErrorType.AUTH_REQUEST);
		LocalDate next = BASE_DATE.plusDays(3);
		mapper.start(BatchJob.KRX_DAILY, next, SECOND);
		mapper.finish(new BatchAttempt(BatchJob.KRX_DAILY, next, SECOND), BatchResult.success(10, 10, 0),
			SECOND.plusMinutes(1));

		assertThat(mapper.existsKrxAuthFailureBetween(BASE_DATE, BASE_DATE)).isFalse();
	}

	private void failed(BatchJob job, LocalDate baseDate, BatchErrorType errorType) {
		mapper.start(job, baseDate, FIRST);
		BatchRunLog log = mapper.find(job, baseDate);
		mapper.finish(new BatchAttempt(job, baseDate, log.startedAt()), BatchResult.failed(errorType, "사유"),
			FIRST.plusMinutes(1));
	}

	private BatchAttempt start(BatchJob job, LocalDateTime now) {
		mapper.start(job, BASE_DATE, now);
		return new BatchAttempt(job, BASE_DATE, now);
	}
}
