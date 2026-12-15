package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * 일상 수집 한 번 (Issue #240, data-pipeline.md 실행 방식과 일상 수집). 누락분 채우기 → KRX → ETFro → 위험 수준 계산 → 공개 순서로 부르고, 이미
 * 성공한 수집은 건너뛴다. 기준일(2097년)은 가짜 값이다.
 */
class DailyCollectionServiceTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);

	private final KrxBackfillService backfillService = mock(KrxBackfillService.class);
	private final KrxDailyPriceService krxService = mock(KrxDailyPriceService.class);
	private final EtfroCollectionService etfroService = mock(EtfroCollectionService.class);
	private final DelistedDateCollectionService delistedDateService = mock(DelistedDateCollectionService.class);
	private final RiskCalcService riskCalcService = mock(RiskCalcService.class);
	private final DailyPublishService publishService = mock(DailyPublishService.class);
	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final DelistingDetectionMapper detectionMapper = mock(DelistingDetectionMapper.class);
	private final DailyPublishMapper publishMapper = mock(DailyPublishMapper.class);
	private final BatchRunContext context = new BatchRunContext(mock(BatchRunLogService.class));

	private DailyCollectionService service;

	@BeforeEach
	void setUp() {
		service = new DailyCollectionService(backfillService, krxService, etfroService, delistedDateService,
			riskCalcService, publishService, runLogMapper, detectionMapper, publishMapper);
		given(backfillService.fillMissing(context, TARGET)).willReturn(List.of());
		given(krxService.collect(context, TARGET, BatchJob.KRX_DAILY)).willReturn(BatchStatus.SUCCESS);
		given(etfroService.collect(context, TARGET)).willReturn(BatchStatus.SUCCESS);
		given(riskCalcService.calculate(context, TARGET)).willReturn(BatchStatus.SUCCESS);
		given(publishService.publish(context, TARGET)).willReturn(DailyPublishService.Outcome.PUBLISHED);
	}

	@Test
	@DisplayName("누락분 채우기가 KRX ③ 인증·요청 오류로 끝나면 같은 키로 목표 거래일을 부르지 않는다")
	void stopsWhenBackfillHitsAuthFailure() {
		LocalDate missing = TARGET.minusDays(1);
		given(backfillService.fillMissing(context, TARGET)).willReturn(List.of(missing));
		given(backfillService.authFailed(missing)).willReturn(true);

		service.run(context, TARGET);

		verifyNoInteractions(krxService, etfroService, riskCalcService, publishService);
	}

	@Test
	@DisplayName("누락분 채우기 → KRX → ETFro → 위험 수준 계산 → 공개 순서로 목표 거래일을 처리한다")
	void runsStepsInOrder() {
		service.run(context, TARGET);

		InOrder order = inOrder(backfillService, krxService, delistedDateService, etfroService, riskCalcService,
			publishService);
		order.verify(backfillService).fillMissing(context, TARGET);
		order.verify(krxService).collect(context, TARGET, BatchJob.KRX_DAILY);
		order.verify(delistedDateService).collect(TARGET);
		order.verify(etfroService).collect(context, TARGET);
		order.verify(riskCalcService).calculate(context, TARGET);
		order.verify(publishService).publish(context, TARGET);
	}

	@Test
	@DisplayName("더 늦은 목표일이 KRX까지 성공한 뒤 도착한 이전 실행은 누락 시세만 확인한다")
	void stopsOlderRunAfterNewerKrxSuccess() {
		LocalDate older = TARGET.minusDays(1);
		given(krxService.collect(context, TARGET, BatchJob.KRX_DAILY)).willAnswer(invocation -> {
			given(detectionMapper.findLatestDailyBaseDate()).willReturn(TARGET);
			succeeded(BatchJob.KRX_DAILY);
			return BatchStatus.SUCCESS;
		});
		given(etfroService.collect(context, TARGET)).willReturn(BatchStatus.PARTIAL, BatchStatus.SUCCESS);

		service.run(context, TARGET);
		clearInvocations(backfillService, krxService, etfroService, riskCalcService, publishService);

		service.run(context, older);

		verify(backfillService).fillMissing(context, older);
		verifyNoInteractions(krxService, etfroService, riskCalcService, publishService);

		service.run(context, TARGET);

		verifyNoInteractions(krxService);
		verify(publishService).publish(context, TARGET);
	}

	@Test
	@DisplayName("공개 기준일보다 이전이면 KRX 이력과 관계없이 누락 시세만 확인한다")
	void stopsOlderRunAfterNewerPublish() {
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET.plusDays(1));

		service.run(context, TARGET);

		verify(backfillService).fillMissing(context, TARGET);
		verifyNoInteractions(krxService, etfroService, riskCalcService, publishService);
	}

	@Test
	@DisplayName("목표 거래일 KRX_DAILY가 이미 SUCCESS면 KRX를 다시 받지 않는다(상장폐지 감지 전제)")
	void skipsSucceededKrxDaily() {
		succeeded(BatchJob.KRX_DAILY);

		service.run(context, TARGET);

		verify(krxService, never()).collect(any(), any(), any());
		verify(etfroService).collect(context, TARGET);
		verify(publishService).publish(context, TARGET);
	}

	@Test
	@DisplayName("공개 전이면 RISK_CALC가 이미 SUCCESS여도 다시 계산한다(누락분 채우기가 지난 시세를 새로 채웠을 수 있다)")
	void recalculatesRiskBeforePublish() {
		succeeded(BatchJob.KRX_DAILY);
		succeeded(BatchJob.RISK_CALC);

		service.run(context, TARGET);

		verify(riskCalcService).calculate(context, TARGET);
		verify(publishService).publish(context, TARGET);
	}

	@Test
	@DisplayName("목표 거래일이 이미 공개됐으면 누락분 채우기만 하고 끝낸다")
	void stopsAfterBackfillWhenAlreadyPublished() {
		succeeded(BatchJob.DAILY_PUBLISH);

		service.run(context, TARGET);

		verify(backfillService).fillMissing(context, TARGET);
		verifyNoInteractions(krxService, etfroService, riskCalcService, publishService);
	}

	@Test
	@DisplayName("KRX가 성공하지 않으면 ETFro·위험 수준 계산·공개를 부르지 않는다")
	void stopsWhenKrxFails() {
		given(krxService.collect(context, TARGET, BatchJob.KRX_DAILY)).willReturn(BatchStatus.FAILED);

		service.run(context, TARGET);

		verifyNoInteractions(etfroService, riskCalcService, publishService);
	}

	@Test
	@DisplayName("ETFro가 PARTIAL이면 위험 수준 계산·공개를 부르지 않는다")
	void stopsWhenEtfroPartial() {
		given(etfroService.collect(context, TARGET)).willReturn(BatchStatus.PARTIAL);

		service.run(context, TARGET);

		verifyNoInteractions(riskCalcService, publishService);
	}

	@Test
	@DisplayName("위험 수준 계산이 실패하면 공개하지 않는다")
	void stopsWhenRiskCalcFails() {
		given(riskCalcService.calculate(context, TARGET)).willReturn(BatchStatus.FAILED);

		service.run(context, TARGET);

		verifyNoInteractions(publishService);
	}

	@Test
	@DisplayName("상장폐지일 조회는 KRX_DAILY가 이미 SUCCESS여도 ETFro 전에 부른다")
	void looksUpDelistedDateWhenKrxAlreadySucceeded() {
		succeeded(BatchJob.KRX_DAILY);

		service.run(context, TARGET);

		InOrder order = inOrder(delistedDateService, etfroService);
		order.verify(delistedDateService).collect(TARGET);
		order.verify(etfroService).collect(context, TARGET);
	}

	@Test
	@DisplayName("상장폐지일 조회가 예외로 끝나도 ETFro·위험 수준 계산·공개로 이어진다")
	void delistedDateExceptionDoesNotStopRun() {
		willThrow(new IllegalStateException("가짜 오류")).given(delistedDateService).collect(TARGET);

		service.run(context, TARGET);

		verify(etfroService).collect(context, TARGET);
		verify(riskCalcService).calculate(context, TARGET);
		verify(publishService).publish(context, TARGET);
	}

	@Test
	@DisplayName("KRX가 성공하지 않거나 이미 공개됐으면 상장폐지일을 조회하지 않는다")
	void skipsDelistedDateWhenKrxNotSuccessOrPublished() {
		given(krxService.collect(context, TARGET, BatchJob.KRX_DAILY)).willReturn(BatchStatus.FAILED);

		service.run(context, TARGET);

		succeeded(BatchJob.DAILY_PUBLISH);
		service.run(context, TARGET);

		verifyNoInteractions(delistedDateService);
	}

	@Test
	@DisplayName("상장폐지일 조회 중 인터럽트되면 다음 단계로 넘어가지 않고 멈춘다")
	void interruptedDelistedDateStopsRun() {
		willAnswer(invocation -> {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("배치 대기 중 인터럽트");
		}).given(delistedDateService).collect(TARGET);

		try {
			assertThatThrownBy(() -> service.run(context, TARGET)).isInstanceOf(IllegalStateException.class);
		} finally {
			Thread.interrupted();
		}

		verifyNoInteractions(etfroService, riskCalcService, publishService);
	}

	@Test
	@DisplayName("상장폐지일 조회가 정상으로 끝나도 인터럽트 상태면 다음 단계로 넘어가지 않고 멈춘다")
	void interruptedAfterDelistedDateReturnStopsRun() {
		willAnswer(invocation -> {
			Thread.currentThread().interrupt();
			return null;
		}).given(delistedDateService).collect(TARGET);

		try {
			assertThatThrownBy(() -> service.run(context, TARGET)).isInstanceOf(IllegalStateException.class);
		} finally {
			Thread.interrupted();
		}

		verifyNoInteractions(etfroService, riskCalcService, publishService);
	}

	private void succeeded(BatchJob job) {
		given(runLogMapper.find(job, TARGET)).willReturn(new BatchRunLog(job, TARGET, BatchStatus.SUCCESS, null, null,
			null, null, null, 0, null, null, null));
	}
}
