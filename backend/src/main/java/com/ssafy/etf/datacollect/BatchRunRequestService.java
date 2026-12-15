package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 배치 수동 실행 요청 (data-pipeline.md 실행 방식과 일상 수집·동시 실행 방지, Issue #240). 공통 실행 잠금을 얻으면 작업을 뒤에서 시작하고 바로
 * 돌아온다. 이미 실행 중이면 새 실행 없이 현재 실행 정보를 돌려준다.
 * <ul>
 *   <li>목표 거래일은 받지 않고 요청 시점의 직전 거래일로 정한다. 지난 기준일을 {@code KRX_DAILY}로 다시 돌리지 않는다(PR #227 리뷰).</li>
 *   <li>일상 수집은 공개 뒤 임베딩 작업까지 이어서 돈다({@link DailyRunService}, Issue #268).</li>
 *   <li>초기 적재는 배포 전 적재 명령과 같은 {@link InitialLoadService}를 쓴다. 운영 중 20거래일보다 오래된 빈 날을 채운다.</li>
 * </ul>
 */
@Service
public class BatchRunRequestService {

	private static final Logger log = LoggerFactory.getLogger(BatchRunRequestService.class);

	private final BatchRunner runner;
	private final DailyRunService dailyRunService;
	private final InitialLoadService initialLoadService;
	private final TradingCalendarService calendarService;
	private final Clock clock;

	public BatchRunRequestService(BatchRunner runner, DailyRunService dailyRunService,
		InitialLoadService initialLoadService, TradingCalendarService calendarService, Clock clock) {
		this.runner = runner;
		this.dailyRunService = dailyRunService;
		this.initialLoadService = initialLoadService;
		this.calendarService = calendarService;
		this.clock = clock;
	}

	public BatchRunRequestResponse requestDailyCollection() {
		LocalDate target = targetTradingDay();
		BatchStartResult result = runner.start(BatchJob.DAILY_PUBLISH, target,
			context -> dailyRunService.run(context, target));
		logRequest(BatchRunType.DAILY_COLLECTION, result);
		return BatchRunRequestResponse.of(result);
	}

	public BatchRunRequestResponse requestInitialLoad() {
		LocalDate t0 = targetTradingDay();
		BatchStartResult result = runner.start(BatchJob.INITIAL_LOAD, InitialLoadService.startDate(t0),
			context -> initialLoadService.load(context, t0));
		logRequest(BatchRunType.INITIAL_LOAD, result);
		return BatchRunRequestResponse.of(result);
	}

	private LocalDate targetTradingDay() {
		return calendarService.calendar().targetTradingDay(clock.instant());
	}

	private static void logRequest(BatchRunType requested, BatchStartResult result) {
		switch (result) {
			case BatchStartResult.Started started -> log.info("배치 수동 실행 시작: type={}, baseDate={}", requested,
				started.run().baseDate());
			case BatchStartResult.AlreadyRunning running -> log.info(
				"다른 배치가 실행 중이라 시작하지 않았다: requested={}, runningJob={}, runningBaseDate={}", requested,
				running.running().job(), running.running().baseDate());
		}
	}
}
