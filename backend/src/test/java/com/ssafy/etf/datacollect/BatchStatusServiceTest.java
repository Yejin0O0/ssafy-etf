package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.support.MutableClock;

/**
 * 배치 상태 조회 (Issue #240, data-pipeline.md 성공 기준·작업 상태와 복구·데이터 유효기간). 작업별 상태와 공개·임베딩 상태를 따로 보여 주고, 개별 작업이
 * 성공해도 공개가 성공하지 않으면 전체 성공으로 보이지 않는다. 날짜(2097년)는 가짜 값이다.
 */
class BatchStatusServiceTest {

	/** 2097-03-12(화) 14:00 KST. 목표 거래일은 2097-03-11(월), 기대 기준일도 2097-03-11이다 */
	private static final Instant NOW = Instant.parse("2097-03-12T05:00:00Z");
	private static final LocalDate TARGET = LocalDate.of(2097, 3, 11);
	private static final LocalDate PREVIOUS = LocalDate.of(2097, 3, 8);
	private static final LocalDateTime STARTED_UTC = LocalDateTime.of(2097, 3, 11, 23, 30);
	private static final LocalDateTime FINISHED_UTC = LocalDateTime.of(2097, 3, 11, 23, 35);
	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final BatchRunner runner = mock(BatchRunner.class);
	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final DailyPublishMapper publishMapper = mock(DailyPublishMapper.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);

	private BatchStatusService service;

	@BeforeEach
	void setUp() {
		given(calendarService.calendar()).willReturn(new TradingCalendar(List.of()));
		given(runner.running()).willReturn(Optional.empty());
		service = new BatchStatusService(runner, runLogMapper, publishMapper, calendarService, new MutableClock(NOW));
	}

	@Test
	@DisplayName("작업별 상태·실패 유형·사유·건수와 목표 거래일이 나오고, 시각은 한국 시각이다")
	void showsJobsForTarget() {
		given(runLogMapper.find(BatchJob.KRX_DAILY, TARGET)).willReturn(log(BatchJob.KRX_DAILY, BatchStatus.SUCCESS));
		given(runLogMapper.find(BatchJob.ETFRO_DAILY, TARGET)).willReturn(new BatchRunLog(BatchJob.ETFRO_DAILY, TARGET,
			BatchStatus.PARTIAL, 100, 97, 3, BatchErrorType.PARTIAL_FAILURE, null, 1, STARTED_UTC, STARTED_UTC,
			FINISHED_UTC));

		BatchStatusResponse status = service.status();

		assertThat(status.targetBaseDate()).isEqualTo(TARGET);
		assertThat(status.jobs()).extracting(BatchJobStatusResponse::job)
			.containsExactly(BatchJob.KRX_DAILY, BatchJob.ETFRO_DAILY, BatchJob.RISK_CALC);
		assertThat(status.jobs().get(0).status()).isEqualTo(BatchJobState.SUCCESS);
		BatchJobStatusResponse etfro = status.jobs().get(1);
		assertThat(etfro.baseDate()).isEqualTo(TARGET);
		assertThat(etfro.status()).isEqualTo(BatchJobState.PARTIAL);
		assertThat(etfro.errorType()).isEqualTo(BatchErrorType.PARTIAL_FAILURE);
		assertThat(etfro.failCount()).isEqualTo(3);
		assertThat(etfro.retryCount()).isEqualTo(1);
		assertThat(etfro.startedAt()).isEqualTo(OffsetDateTime.of(2097, 3, 12, 8, 30, 0, 0, KST));
		assertThat(etfro.finishedAt()).isEqualTo(OffsetDateTime.of(2097, 3, 12, 8, 35, 0, 0, KST));
		assertThat(status.jobs().get(2).status()).isEqualTo(BatchJobState.WAITING);
		assertThat(status.jobs().get(2).baseDate()).isEqualTo(TARGET);
	}

	@Test
	@DisplayName("기존 예외 원문은 응답에서 가리고 허용된 KRX 실패 사유는 유지한다")
	void exposesOnlySafeReasons() {
		LocalDate start = InitialLoadService.startDate(TARGET);
		given(runLogMapper.find(BatchJob.INITIAL_LOAD, start))
			.willReturn(new BatchRunLog(BatchJob.INITIAL_LOAD, start, BatchStatus.FAILED, null, null, null,
				null, "작업 예외로 중단: PRIVATE_MARKER", 0, STARTED_UTC, STARTED_UTC, FINISHED_UTC));
		given(runLogMapper.find(BatchJob.KRX_DAILY, TARGET))
			.willReturn(new BatchRunLog(BatchJob.KRX_DAILY, TARGET, BatchStatus.FAILED, null, null, null,
				BatchErrorType.TRANSIENT_CALL, "KRX 오류 응답 status=503", 0, STARTED_UTC, STARTED_UTC,
				FINISHED_UTC));

		BatchStatusResponse status = service.status();

		assertThat(status.initialLoad().status()).isEqualTo(BatchJobState.FAILED);
		assertThat(status.initialLoad().errorMessage()).isEqualTo("작업 실패");
		assertThat(status.jobs().getFirst().errorMessage()).isEqualTo("KRX 오류 응답 status=503");
	}

	@Test
	@DisplayName("KRX·ETFro·위험 수준 계산이 모두 성공해도 DAILY_PUBLISH 기록이 없으면 공개 상태는 대기 중이고 지연이다")
	void jobsSucceededButNotPublished() {
		given(runLogMapper.find(BatchJob.KRX_DAILY, TARGET)).willReturn(log(BatchJob.KRX_DAILY, BatchStatus.SUCCESS));
		given(runLogMapper.find(BatchJob.ETFRO_DAILY, TARGET))
			.willReturn(log(BatchJob.ETFRO_DAILY, BatchStatus.SUCCESS));
		given(runLogMapper.find(BatchJob.RISK_CALC, TARGET)).willReturn(log(BatchJob.RISK_CALC, BatchStatus.SUCCESS));
		given(publishMapper.findPublishedBaseDate()).willReturn(PREVIOUS);

		BatchStatusResponse status = service.status();

		assertThat(status.jobs()).allSatisfy(job -> assertThat(job.status()).isEqualTo(BatchJobState.SUCCESS));
		assertThat(status.publish().job()).isEqualTo(BatchJob.DAILY_PUBLISH);
		assertThat(status.publish().status()).isEqualTo(BatchJobState.WAITING);
		assertThat(status.publishedBaseDate()).isEqualTo(PREVIOUS);
		assertThat(status.expectedBaseDate()).isEqualTo(TARGET);
		assertThat(status.delayed()).isTrue();
	}

	@Test
	@DisplayName("DAILY_PUBLISH가 실패면 공개 상태는 FAILED로 나오고 전체 성공이 아니다")
	void publishFailed() {
		given(runLogMapper.find(BatchJob.DAILY_PUBLISH, TARGET))
			.willReturn(log(BatchJob.DAILY_PUBLISH, BatchStatus.FAILED));

		assertThat(service.status().publish().status()).isEqualTo(BatchJobState.FAILED);
	}

	@Test
	@DisplayName("공개가 성공하고 공개 기준일이 기대 기준일이면 지연이 아니며, 임베딩 상태는 공개와 따로 나온다")
	void publishedAndEmbeddingSeparate() {
		given(runLogMapper.find(BatchJob.DAILY_PUBLISH, TARGET))
			.willReturn(log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS));
		given(runLogMapper.find(BatchJob.EMBEDDING, TARGET)).willReturn(log(BatchJob.EMBEDDING, BatchStatus.PARTIAL));
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET);

		BatchStatusResponse status = service.status();

		assertThat(status.publish().status()).isEqualTo(BatchJobState.SUCCESS);
		assertThat(status.embedding().job()).isEqualTo(BatchJob.EMBEDDING);
		assertThat(status.embedding().status()).isEqualTo(BatchJobState.PARTIAL);
		assertThat(status.delayed()).isFalse();
	}

	@Test
	@DisplayName("공개본이 없으면 공개 기준일은 null이고 지연이다")
	void noPublishedData() {
		BatchStatusResponse status = service.status();

		assertThat(status.publishedBaseDate()).isNull();
		assertThat(status.delayed()).isTrue();
		assertThat(status.embedding().status()).isEqualTo(BatchJobState.WAITING);
	}

	@Test
	@DisplayName("초기 적재 상태는 지금 요청하면 쓸 적재 시작일의 INITIAL_LOAD 이력이고, 실행 중인 실행이 있으면 함께 나온다")
	void initialLoadAndRunning() {
		LocalDate start = InitialLoadService.startDate(TARGET);
		given(runLogMapper.find(BatchJob.INITIAL_LOAD, start))
			.willReturn(new BatchRunLog(BatchJob.INITIAL_LOAD, start, BatchStatus.RUNNING, null, null, null, null,
				null, 0, STARTED_UTC, STARTED_UTC, null));
		given(runner.running()).willReturn(Optional.of(new BatchRun(BatchJob.INITIAL_LOAD, start,
			STARTED_UTC.toInstant(ZoneOffset.UTC))));

		BatchStatusResponse status = service.status();

		assertThat(status.initialLoad().baseDate()).isEqualTo(start);
		assertThat(status.initialLoad().status()).isEqualTo(BatchJobState.RUNNING);
		assertThat(status.initialLoad().finishedAt()).isNull();
		assertThat(status.running()).isEqualTo(new BatchRunResponse(BatchRunType.INITIAL_LOAD, start,
			OffsetDateTime.of(2097, 3, 12, 8, 30, 0, 0, KST)));
	}

	@Test
	@DisplayName("실행 중인 실행이 없으면 running은 null이다")
	void notRunning() {
		assertThat(service.status().running()).isNull();
	}

	private static BatchRunLog log(BatchJob job, BatchStatus status) {
		return new BatchRunLog(job, TARGET, status, null, null, null, null, null, 0, STARTED_UTC, STARTED_UTC,
			FINISHED_UTC);
	}
}
