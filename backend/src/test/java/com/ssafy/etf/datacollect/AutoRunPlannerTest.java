package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 자동 실행이 정시마다 무엇을 할지 정한다 (data-pipeline.md 재시도·작업 상태와 복구, Issue #268). 기준일(2097년)은 가짜 값이다. 2097-03-06은 금요일이다.
 */
class AutoRunPlannerTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);
	private static final TradingCalendar CALENDAR = new TradingCalendar(List.of());

	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final AutoRunPlanner planner = new AutoRunPlanner(runLogMapper);

	@BeforeEach
	void setUp() {
		given(runLogMapper.existsKrxAuthFailureBetween(any(), any())).willReturn(false);
	}

	@Test
	@DisplayName("이력이 없으면 일상 수집을 시작한다")
	void collectsWhenNoHistory() {
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.COLLECT);
	}

	@Test
	@DisplayName("② 미반영으로 끝났으면 다음 정시에 일상 수집을 다시 시작한다")
	void retriesNotReflected() {
		log(BatchJob.KRX_DAILY, BatchStatus.FAILED, BatchErrorType.NOT_REFLECTED);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.COLLECT);
	}

	@Test
	@DisplayName("ETFro가 PARTIAL이면 다음 정시에 다시 시작한다(①·② 종목만 다시 부른다)")
	void retriesPartialEtfro() {
		log(BatchJob.KRX_DAILY, BatchStatus.SUCCESS, null);
		log(BatchJob.ETFRO_DAILY, BatchStatus.PARTIAL, BatchErrorType.PARTIAL_FAILURE);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.COLLECT);
	}

	@Test
	@DisplayName("공개와 임베딩이 모두 성공했으면 더 시도하지 않는다")
	void skipsWhenPublishedAndEmbedded() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS, null);
		log(BatchJob.EMBEDDING, BatchStatus.SUCCESS, null);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);
	}

	@Test
	@DisplayName("임베딩이 임베딩 API ③으로 FAILED면 임베딩도 자동으로 다시 돌지 않는다(담당자가 수동 갱신)")
	void skipsEmbeddingAuthFailure() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS, null);
		log(BatchJob.EMBEDDING, BatchStatus.FAILED, BatchErrorType.AUTH_REQUEST);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);
	}

	@Test
	@DisplayName("공개는 성공했는데 임베딩이 없거나 PARTIAL·FAILED면 임베딩만 다시 돈다")
	void embeddingOnlyAfterPublish() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS, null);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.EMBEDDING_ONLY);

		log(BatchJob.EMBEDDING, BatchStatus.PARTIAL, BatchErrorType.PARTIAL_FAILURE);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.EMBEDDING_ONLY);

		log(BatchJob.EMBEDDING, BatchStatus.FAILED, null);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.EMBEDDING_ONLY);
	}

	@Test
	@DisplayName("공개가 성공했으면 ③ 이력이 남아 있어도 임베딩만 다시 돈다")
	void embeddingOnlyEvenWithAuthFailure() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS, null);
		given(runLogMapper.existsKrxAuthFailureBetween(any(), any())).willReturn(true);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.EMBEDDING_ONLY);
	}

	@Test
	@DisplayName("T와 그 앞 20거래일 안에 KRX ③ 이력이 남아 있으면 KRX 작업(누락분 포함)을 시작하지 않는다")
	void skipsWhileKrxAuthFailureRemains() {
		given(runLogMapper.existsKrxAuthFailureBetween(TARGET.minusDays(28), TARGET)).willReturn(true);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);
	}

	@Test
	@DisplayName("목표 거래일의 KRX·ETFro가 ④로 FAILED면 자동 재시도하지 않는다")
	void skipsValidationFailure() {
		log(BatchJob.KRX_DAILY, BatchStatus.FAILED, BatchErrorType.VALIDATION);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);

		log(BatchJob.KRX_DAILY, BatchStatus.SUCCESS, null);
		log(BatchJob.ETFRO_DAILY, BatchStatus.FAILED, BatchErrorType.VALIDATION);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);
	}

	@Test
	@DisplayName("목표 거래일의 ETFro가 ③으로 FAILED면 자동 재시도하지 않는다(담당자가 수동 갱신)")
	void skipsEtfroAuthFailure() {
		log(BatchJob.KRX_DAILY, BatchStatus.SUCCESS, null);
		log(BatchJob.ETFRO_DAILY, BatchStatus.FAILED, BatchErrorType.AUTH_REQUEST);

		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.SKIP);
	}

	@Test
	@DisplayName("① 일시적 호출 실패나 사유 없는 FAILED(서버 종료 등)는 다음 정시에 다시 시작한다")
	void retriesTransientAndInterrupted() {
		log(BatchJob.KRX_DAILY, BatchStatus.FAILED, BatchErrorType.TRANSIENT_CALL);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.COLLECT);

		log(BatchJob.KRX_DAILY, BatchStatus.FAILED, null);
		assertThat(plan()).isEqualTo(AutoRunPlanner.Plan.COLLECT);
	}

	private AutoRunPlanner.Plan plan() {
		return planner.plan(TARGET, CALENDAR);
	}

	private void log(BatchJob job, BatchStatus status, BatchErrorType errorType) {
		LocalDateTime now = LocalDateTime.of(2097, 3, 9, 0, 0);
		given(runLogMapper.find(job, TARGET)).willReturn(
			new BatchRunLog(job, TARGET, status, null, null, null, errorType, null, 0, now, now, now));
	}
}
