package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.updates.EtfChangeUpdateService;
import com.ssafy.etf.updates.EtfChangeUpdateService.EtfChanges;

/**
 * 공개 트랜잭션 (ADR 0030, Issue #231). 현재 시세 다시 만들기, 준비 테이블 6개 → 공개 테이블, 보수 변경 기록, ETF 자체 변화 소식(Issue
 * #350), 공개 기준일, 그 목표 거래일 {@code DAILY_PUBLISH}의 {@code SUCCESS} 기록을 한 트랜잭션에서 커밋한다. 하나라도 실패하면(커밋 실패 포함) 아무것도 남지 않고 마지막
 * 공개본이 그대로다.
 */
@Service
public class DailyPublishWriter {

	private final DailyPublishMapper mapper;
	private final ClosingPriceSnapshotService closingPriceSnapshotService;
	private final EtfChangeUpdateService etfChangeUpdateService;
	private final Clock clock;

	public DailyPublishWriter(DailyPublishMapper mapper, ClosingPriceSnapshotService closingPriceSnapshotService,
		EtfChangeUpdateService etfChangeUpdateService, Clock clock) {
		this.mapper = mapper;
		this.closingPriceSnapshotService = closingPriceSnapshotService;
		this.etfChangeUpdateService = etfChangeUpdateService;
		this.clock = clock;
	}

	/**
	 * @return 공개한 준비 종목 수
	 */
	@Transactional
	public int publish(BatchRunContext context, BatchAttempt attempt, LocalDate targetBaseDate) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		closingPriceSnapshotService.rebuild(targetBaseDate);
		// 이전 값은 공개 테이블에 있으므로 옮기기 전에 읽는다
		EtfChanges etfChanges = etfChangeUpdateService.detect();
		mapper.upsertEtf();
		mapper.insertFeeChanges(targetBaseDate, now);
		mapper.upsertFee();
		mapper.upsertCurrentPrice();
		mapper.deleteStagedHoldings();
		mapper.insertStagedHoldings();
		mapper.upsertDistribution();
		mapper.upsertRiskLevel();
		etfChangeUpdateService.record(etfChanges, targetBaseDate);
		mapper.upsertPublishState(targetBaseDate, now);
		int staged = mapper.countStaged();
		context.finishInTransaction(attempt, BatchResult.success(staged, staged, 0));
		return staged;
	}
}
