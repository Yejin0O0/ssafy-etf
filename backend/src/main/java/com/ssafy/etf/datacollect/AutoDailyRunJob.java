package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 배치 자동 실행 (data-pipeline.md 실행 방식과 일상 수집·재시도·시간대, Issue #268). 거래일 08:30에 일상 수집을 시작하고, 끝나지 않았으면
 * 09:30·10:30·11:30·12:30에 다시 시도한다. 12:30이 마지막 자동 시작 시각이다.
 * <ul>
 *   <li>{@code etf.batch.enabled}가 false면 등록하지 않는다(BE 컨벤션 9절). 개발 중에는 끄고 시연 때 켠다.</li>
 *   <li>서버 시작만으로 수집하지 않는다. 서버가 꺼져 있던 시간의 자동 실행은 따라잡지 않고 담당자가 수동 갱신한다.</li>
 *   <li>목표 거래일은 수동 갱신과 같이 요청 시점의 직전 거래일이다. 할 일은 {@link AutoRunPlanner}가 이력으로 정한다.</li>
 *   <li>공통 실행 잠금을 얻지 못하면(수동 갱신·이전 실행이 진행 중) 건너뛴다. 13:00 전에 시작한 실행은 중단하지 않는다.</li>
 *   <li>잠금을 얻은 뒤 이력으로 할 일을 다시 정한다. 잠금 전 판단과 획득 사이에 다른 실행이 ③·④ 실패나 임베딩 성공을 남겼을 수 있다(PR #271 리뷰).</li>
 *   <li>초기 적재 명령({@code --batch.initial-load=true})으로 켠 프로세스에서는 돌지 않는다. 그 프로세스는 적재만 한다.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)
public class AutoDailyRunJob {

	private static final Logger log = LoggerFactory.getLogger(AutoDailyRunJob.class);

	private final BatchRunner runner;
	private final DailyRunService dailyRunService;
	private final AutoRunPlanner planner;
	private final TradingCalendarService calendarService;
	private final Clock clock;
	private final boolean initialLoad;

	public AutoDailyRunJob(BatchRunner runner, DailyRunService dailyRunService, AutoRunPlanner planner,
		TradingCalendarService calendarService, Clock clock, ApplicationArguments arguments) {
		this.runner = runner;
		this.dailyRunService = dailyRunService;
		this.planner = planner;
		this.calendarService = calendarService;
		this.clock = clock;
		this.initialLoad = InitialLoadCommand.isRequested(arguments.getSourceArgs());
	}

	@Scheduled(cron = "0 30 8-12 * * MON-FRI", zone = "Asia/Seoul")
	public void run() {
		if (initialLoad) {
			log.info("초기 적재 명령으로 켠 프로세스라 자동 실행을 하지 않는다");
			return;
		}
		Instant now = clock.instant();
		TradingCalendar calendar = calendarService.calendar();
		LocalDate today = now.atZone(TradingCalendar.KOREA).toLocalDate();
		if (!calendar.isTradingDay(today)) {
			log.info("거래일이 아니라 자동 실행을 하지 않는다: today={}", today);
			return;
		}
		LocalDate target = calendar.targetTradingDay(now);
		AutoRunPlanner.Plan plan = planner.plan(target, calendar);
		if (plan == AutoRunPlanner.Plan.SKIP) {
			log.info("자동 실행을 건너뛴다: target={}", target);
			return;
		}
		// 임베딩만 다시 돌 때도 일상 수집의 한 부분이므로 대표 작업은 DAILY_PUBLISH다(상태 조회의 실행 종류 DAILY_COLLECTION)
		BatchStartResult result = runner.start(BatchJob.DAILY_PUBLISH, target, context -> runPlanned(context, target,
			calendar));
		switch (result) {
			case BatchStartResult.Started started -> log.info("자동 실행이 잠금을 얻었다. 할 일은 잠금 안에서 다시 정한다: plan={}, target={}",
				plan, target);
			case BatchStartResult.AlreadyRunning running -> log.info(
				"다른 배치가 실행 중이라 자동 실행을 건너뛴다: plan={}, target={}, runningJob={}, runningBaseDate={}", plan, target,
				running.running().job(), running.running().baseDate());
		}
	}

	/** 잠금 안에서 할 일을 다시 정하고 그대로 돈다 */
	private void runPlanned(BatchRunContext context, LocalDate target, TradingCalendar calendar) {
		switch (planner.plan(target, calendar)) {
			case COLLECT -> {
				log.info("배치 자동 실행 시작(일상 수집): target={}", target);
				dailyRunService.run(context, target);
			}
			case EMBEDDING_ONLY -> {
				log.info("배치 자동 실행 시작(임베딩만): target={}", target);
				dailyRunService.runEmbedding(context, target);
			}
			case SKIP -> log.info("잠금을 얻는 사이 이력이 바뀌어 자동 실행을 건너뛴다: target={}", target);
		}
	}
}
