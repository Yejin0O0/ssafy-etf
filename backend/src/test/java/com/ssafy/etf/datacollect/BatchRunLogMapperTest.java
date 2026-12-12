package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 수집 이력 SQL을 실제 테이블로 확인한다 (data-pipeline.md 수집 이력, Issue #179).
 */
@DbTest
class BatchRunLogMapperTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final Instant FIRST = Instant.parse("2026-12-04T23:30:00Z");
	private static final Instant SECOND = Instant.parse("2026-12-05T00:30:00Z");

	@Autowired
	private BatchRunLogMapper mapper;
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
	@DisplayName("같은 작업·기준일로 다시 실행하면 이력 행이 하나로 유지되고 상태·건수가 갱신된다")
	void rerunUpdatesSameRow() {
		mapper.start(BatchJob.ETFRO_DAILY, BASE_DATE, FIRST);
		mapper.finish(BatchJob.ETFRO_DAILY, BASE_DATE,
			new BatchResult(BatchStatus.PARTIAL, 100, 90, 10, BatchErrorType.PARTIAL_FAILURE, "실패 종목 1% 초과"),
			FIRST.plusSeconds(60));

		mapper.start(BatchJob.ETFRO_DAILY, BASE_DATE, SECOND);
		mapper.finish(BatchJob.ETFRO_DAILY, BASE_DATE, BatchResult.success(100, 100, 0), SECOND.plusSeconds(60));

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
		assertThat(log.finishedAt()).isEqualTo(SECOND.plusSeconds(60));
	}

	@Test
	@DisplayName("다시 시작하면 이전 실행의 건수·사유·종료 시각을 지운다")
	void restartClearsPreviousResult() {
		mapper.start(BatchJob.RISK_CALC, BASE_DATE, FIRST);
		mapper.finish(BatchJob.RISK_CALC, BASE_DATE, BatchResult.failed(null, "계산 오류"), FIRST.plusSeconds(60));

		mapper.start(BatchJob.RISK_CALC, BASE_DATE, SECOND);

		BatchRunLog log = mapper.find(BatchJob.RISK_CALC, BASE_DATE);
		assertThat(log.status()).isEqualTo(BatchStatus.RUNNING);
		assertThat(log.totalCount()).isNull();
		assertThat(log.errorMessage()).isNull();
		assertThat(log.finishedAt()).isNull();
	}

	@Test
	@DisplayName("heartbeat는 RUNNING 이력만 갱신한다")
	void heartbeatTouchesOnlyRunning() {
		mapper.start(BatchJob.KRX_DAILY, BASE_DATE, FIRST);
		mapper.start(BatchJob.KRX_BACKFILL, BASE_DATE, FIRST);
		mapper.finish(BatchJob.KRX_BACKFILL, BASE_DATE, BatchResult.success(10, 10, 0), FIRST);

		mapper.touchHeartbeat(SECOND);

		assertThat(mapper.find(BatchJob.KRX_DAILY, BASE_DATE).heartbeatAt()).isEqualTo(SECOND);
		assertThat(mapper.find(BatchJob.KRX_BACKFILL, BASE_DATE).heartbeatAt()).isEqualTo(FIRST);
	}

	@Test
	@DisplayName("남은 RUNNING 이력은 FAILED와 사유로 바뀌고 끝난 이력은 그대로다")
	void failRunningMarksOnlyRunning() {
		mapper.start(BatchJob.KRX_DAILY, BASE_DATE, FIRST);
		mapper.start(BatchJob.DAILY_PUBLISH, BASE_DATE, FIRST);
		mapper.finish(BatchJob.DAILY_PUBLISH, BASE_DATE, BatchResult.success(1, 1, 0), FIRST);

		mapper.failRunning("서버 종료로 중단", SECOND);

		BatchRunLog interrupted = mapper.find(BatchJob.KRX_DAILY, BASE_DATE);
		assertThat(interrupted.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(interrupted.errorMessage()).isEqualTo("서버 종료로 중단");
		assertThat(interrupted.finishedAt()).isEqualTo(SECOND);
		assertThat(mapper.find(BatchJob.DAILY_PUBLISH, BASE_DATE).status()).isEqualTo(BatchStatus.SUCCESS);
	}
}
