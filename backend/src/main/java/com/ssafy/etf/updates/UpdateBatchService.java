package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.BatchAttempt;
import com.ssafy.etf.datacollect.BatchJob;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchRunContext;
import com.ssafy.etf.datacollect.BatchRunner;
import com.ssafy.etf.datacollect.BatchStartResult;

/**
 * ETF 소식 작업을 소식 전용 실행 잠금으로 뒤에서 돌리고 수집 이력({@code batch_run_log})을 남긴다 (data-pipeline.md 'ETF 소식 수집').
 * 이력의 기준일은 실행한 한국 날짜다. 하루 세 번 실행은 같은 행을 갱신한다. 이어 받기는 이 이력이 아니라 출처 상태를 읽는다.
 * 자동 실행과 수동 실행이 같은 메서드를 쓴다. 이미 소식 작업이 돌고 있으면 시작하지 않는다.
 */
@Service
public class UpdateBatchService {

	private static final Logger log = LoggerFactory.getLogger(UpdateBatchService.class);

	private final BatchRunner runner;
	private final UpdateCompanySyncService syncService;
	private final DartCollectService dartService;
	private final SecCollectService secService;
	private final BokRateCollectService bokService;
	private final Clock clock;

	public UpdateBatchService(
		@Qualifier(UpdateConfig.RUNNER)
		BatchRunner runner, UpdateCompanySyncService syncService, DartCollectService dartService,
		SecCollectService secService, BokRateCollectService bokService, Clock clock) {
		this.runner = runner;
		this.syncService = syncService;
		this.dartService = dartService;
		this.secService = secService;
		this.bokService = bokService;
		this.clock = clock;
	}

	/** 기업 연결표 동기화 */
	public BatchStartResult startCompanySync() {
		return start(BatchJob.UPDATE_COMPANY_SYNC, context -> record(context, BatchJob.UPDATE_COMPANY_SYNC,
			syncService::sync));
	}

	/** 공시 수집. DART 다음 SEC를 돈다. 한쪽이 실패해도 다른 쪽은 돈다(출처가 다르다). 수집 중 예외도 각 수집이 실패 결과로 바꾼다 */
	public BatchStartResult startDisclosureCollection() {
		return start(BatchJob.DART_COLLECT, this::collectDisclosures);
	}

	/** 기준금리 수집(ECOS) */
	public BatchStartResult startBaseRateCollection() {
		return start(BatchJob.BOK_RATE, context -> record(context, BatchJob.BOK_RATE, bokService::collect));
	}

	/** 18:00 실행. 공시 수집 다음 기준금리 수집을 한 잠금 안에서 돈다. 공시 수집 이력 기록이 실패해도 기준금리는 돈다(출처가 다르다) */
	public BatchStartResult startEveningCollection() {
		return start(BatchJob.DART_COLLECT, context -> {
			RuntimeException disclosureFailure = null;
			try {
				collectDisclosures(context);
			} catch (RuntimeException e) {
				log.error("공시 수집 이력을 남기지 못했다. 기준금리 수집은 이어 간다", e);
				disclosureFailure = e;
			}
			try {
				record(context, BatchJob.BOK_RATE, bokService::collect);
			} catch (RuntimeException e) {
				if (disclosureFailure != null) {
					e.addSuppressed(disclosureFailure);
				}
				throw e;
			}
			if (disclosureFailure != null) {
				throw disclosureFailure;
			}
		});
	}

	private void collectDisclosures(BatchRunContext context) {
		// DART 이력 기록이 실패해도 SEC는 돈다. 그 예외는 SEC 뒤에 다시 던져 실행기가 열린 DART 시도를 실패로 남기게 한다
		RuntimeException dartFailure = null;
		try {
			record(context, BatchJob.DART_COLLECT, dartService::collect);
		} catch (RuntimeException e) {
			log.error("DART 공시 수집 이력을 남기지 못했다. SEC 수집은 이어 간다", e);
			dartFailure = e;
		}
		try {
			record(context, BatchJob.SEC_COLLECT, secService::collect);
		} catch (RuntimeException e) {
			if (dartFailure != null) {
				e.addSuppressed(dartFailure);
			}
			throw e;
		}
		if (dartFailure != null) {
			throw dartFailure;
		}
	}

	private BatchStartResult start(BatchJob job, java.util.function.Consumer<BatchRunContext> work) {
		BatchStartResult result = runner.start(job, today(), work::accept);
		switch (result) {
			case BatchStartResult.Started started -> log.info("ETF 소식 작업 시작: job={}", job);
			case BatchStartResult.AlreadyRunning running -> log.info(
				"다른 ETF 소식 작업이 실행 중이라 시작하지 않았다: requested={}, runningJob={}", job, running.running().job());
		}
		return result;
	}

	private void record(BatchRunContext context, BatchJob job, Supplier<BatchResult> work) {
		BatchAttempt attempt = context.start(job, today());
		context.finish(attempt, work.get());
	}

	private LocalDate today() {
		return clock.instant().atZone(UpdateWindow.KOREA).toLocalDate();
	}
}
