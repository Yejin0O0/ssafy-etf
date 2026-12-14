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
		BatchStartResult result = runner.start(BatchJob.INITIAL_LOAD, start, context -> {
			try {
				done.complete(loadService.load(context, t0));
			} catch (RuntimeException | Error e) {
				// Error도 기다림을 풀어 종료 코드 없이 멈추지 않게 한다. 이력은 BatchRunner가 FAILED로 남긴다
				done.completeExceptionally(e);
				throw e;
			}
		});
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
		} catch (ExecutionException e) {
			// 원인과 FAILED 기록은 BatchRunner가 남긴다
			exitCode = FAILURE;
			log.error("초기 적재가 예외로 끝났다: cause={}", e.getCause().getClass().getSimpleName());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			exitCode = FAILURE;
			log.error("초기 적재 결과를 기다리다 중단됐다");
		}
	}

	/**
	 * 적재 결과를 기다린다. 작업이 불리기 전에 실행이 끝나면(heartbeat 등록 실패 등) 결과가 영영 오지 않으므로, 잠금이 이 실행에서 풀렸는데 결과가 없으면 실패로 본다.
	 * 작업은 결과를 남긴 뒤에 잠금을 풀므로, 잠금이 풀린 뒤 결과를 한 번 더 확인한다.
	 */
	private BatchStatus await(CompletableFuture<BatchStatus> done, BatchRun run)
		throws ExecutionException, InterruptedException {
		while (true) {
			try {
				return done.get(pollInterval.toMillis(), TimeUnit.MILLISECONDS);
			} catch (TimeoutException e) {
				if (runner.running().filter(run::equals).isEmpty()) {
					if (done.isDone()) {
						return done.get();
					}
					log.error("초기 적재 작업이 시작되지 못하고 실행이 끝났다: 서버 로그의 배치 작업 예외를 본다");
					return BatchStatus.FAILED;
				}
			}
		}
	}

	@Override
	public int getExitCode() {
		return exitCode;
	}
}
