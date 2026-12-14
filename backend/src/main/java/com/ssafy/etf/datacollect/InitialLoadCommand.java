package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.stereotype.Component;

/**
 * 배포 전 초기 적재 명령 (data-pipeline.md 초기 적재, Issue #225). {@code --batch.initial-load=true}로 켰을 때만 만들어진다. 웹 서버 없이
 * 켜져({@code EtfApplication}) 공통 실행 잠금으로 적재를 돌리고, 끝날 때까지 기다린 뒤 결과를 종료 코드로 돌려준다. 평소 서버 시작에는 돌지
 * 않는다. 운영 중 실행은 ADMIN 배치 API가 같은 {@link InitialLoadService}를 쓴다.
 */
@Component
@ConditionalOnProperty(name = InitialLoadCommand.OPTION, havingValue = "true")
public class InitialLoadCommand implements ApplicationRunner, ExitCodeGenerator {

	private static final Logger log = LoggerFactory.getLogger(InitialLoadCommand.class);

	static final String OPTION = "batch.initial-load";

	private static final int SUCCESS = 0;
	private static final int FAILURE = 1;

	private final BatchRunner runner;
	private final InitialLoadService loadService;
	private final TradingCalendarService calendarService;
	private final Clock clock;
	/** 적재 결과를 기다리다 실행이 끝났는지 확인하는 간격 */
	private final Duration pollInterval;

	private volatile int exitCode = FAILURE;

	@Autowired
	public InitialLoadCommand(BatchRunner runner, InitialLoadService loadService,
		TradingCalendarService calendarService,
		Clock clock) {
		this(runner, loadService, calendarService, clock, Duration.ofSeconds(10));
	}

	InitialLoadCommand(BatchRunner runner, InitialLoadService loadService, TradingCalendarService calendarService,
		Clock clock, Duration pollInterval) {
		this.runner = runner;
		this.loadService = loadService;
		this.calendarService = calendarService;
		this.clock = clock;
		this.pollInterval = pollInterval;
	}

	/** 명령 인자에 {@code --batch.initial-load=true}가 있는지. 있으면 웹 서버 없이 켜고 적재가 끝나면 종료한다 */
	public static boolean isRequested(String[] args) {
		return "true".equals(new SimpleCommandLinePropertySource(args).getProperty(OPTION));
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!isRequested(args.getSourceArgs())) {
			// .env·환경변수·설정 파일로 켜진 옵션은 웹 서버 시작을 적재 시간만큼 막으므로 따르지 않는다
			log.warn("초기 적재는 명령 인자 --{}=true로만 실행한다. 다른 곳에 적힌 옵션은 무시한다", OPTION);
			exitCode = SUCCESS;
			return;
		}
		LocalDate t0 = calendarService.calendar().targetTradingDay(clock.instant());
		LocalDate start = InitialLoadService.startDate(t0);
		CompletableFuture<BatchStatus> done = new CompletableFuture<>();
		// 예외·Error는 그대로 BatchRunner로 보낸다. BatchRunner가 열린 이력을 FAILED로 남기고 잠금을 푼 뒤에 await가 실패로 본다
		BatchStartResult result = runner.start(BatchJob.INITIAL_LOAD, start,
			context -> done.complete(loadService.load(context, t0)));
		if (result instanceof BatchStartResult.AlreadyRunning running) {
			log.warn("다른 배치가 실행 중이라 초기 적재를 시작하지 않았다: job={}, baseDate={}", running.running().job(),
				running.running().baseDate());
			exitCode = FAILURE;
			return;
		}
		log.info("초기 적재 시작: start={}, t0={}", start, t0);
		BatchRun run = ((BatchStartResult.Started)result).run();
		try {
			BatchStatus status = await(done, run);
			exitCode = status == BatchStatus.SUCCESS ? SUCCESS : FAILURE;
			log.info("초기 적재 결과: status={}. 기준일별 결과는 batch_run_log의 KRX_BACKFILL에 있다", status);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			exitCode = FAILURE;
			log.error("초기 적재 결과를 기다리다 중단됐다");
		}
	}

	/**
	 * 적재 결과를 기다린다. 결과는 적재가 정상으로 끝났을 때만 온다. 적재가 예외로 끝났거나 작업이 불리기 전에 실행이 끝나면(heartbeat 등록 실패 등) 결과가
	 * 오지 않는다. 그래서 잠금이 이 실행에서 풀렸는데 결과가 없으면 실패로 본다. BatchRunner는 실패 이력을 남긴 뒤에 잠금을 풀므로, 명령이 끝날 때 이력은
	 * 이미 {@code FAILED}다. 정상 결과도 잠금보다 먼저 남으므로 잠금이 풀린 뒤 결과를 한 번 더 확인한다.
	 */
	private BatchStatus await(CompletableFuture<BatchStatus> done, BatchRun run) throws InterruptedException {
		while (true) {
			try {
				return done.get(pollInterval.toMillis(), TimeUnit.MILLISECONDS);
			} catch (TimeoutException e) {
				if (runner.running().filter(run::equals).isEmpty()) {
					if (done.isDone()) {
						return done.join();
					}
					log.error("초기 적재가 결과 없이 끝났다(작업 예외 등): batch_run_log와 위의 배치 작업 예외 로그를 본다");
					return BatchStatus.FAILED;
				}
			} catch (ExecutionException e) {
				// 결과는 정상 완료로만 채우므로 오지 않는다
				throw new IllegalStateException(e);
			}
		}
	}

	@Override
	public int getExitCode() {
		return exitCode;
	}
}
