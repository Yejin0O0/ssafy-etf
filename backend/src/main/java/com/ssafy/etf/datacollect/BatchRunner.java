package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

/**
 * 모든 배치 실행이 쓰는 공통 실행 잠금 (data-pipeline.md 동시 실행 방지). 정기 수집, 수동 갱신, 재시도, 누락분 채우기,
 * 초기 적재, 임베딩 작업이 이것으로 시작한다.
 * <ul>
 *   <li>잠금의 확인과 획득을 원자적으로 한다. {@code RUNNING} 이력 조회로 막지 않는다.</li>
 *   <li>이미 실행 중이면 시작하지 않고 현재 실행 정보를 돌려준다.</li>
 *   <li>작업은 배치 실행기에서 뒤에서 돌고, 성공·실패·예외 뒤 반드시 잠금을 푼다.</li>
 *   <li>실행 중에는 1분마다 이 실행이 시작한 {@code RUNNING} 이력의 heartbeat를 갱신한다. 예외로 끝나면 그 이력만 FAILED로 남긴다.</li>
 * </ul>
 * 단일 Spring Boot 인스턴스 전제다. 서버를 여러 대로 늘리면 인스턴스 간 잠금을 따로 정한다.
 * ETF 소식 작업은 같은 클래스의 다른 인스턴스(잠금)를 쓴다({@code UpdateConfig}). 이름 없이 주입하면 이 공통 잠금이다.
 */
@Primary
@Component
public class BatchRunner {

	private static final Logger log = LoggerFactory.getLogger(BatchRunner.class);

	static final Duration HEARTBEAT_INTERVAL = Duration.ofMinutes(1);

	private final Executor executor;
	private final TaskScheduler scheduler;
	private final BatchRunLogService logService;
	private final Clock clock;

	/** 잠금. 비어 있으면 실행 중인 배치가 없다 */
	private final AtomicReference<BatchRun> current = new AtomicReference<>();

	public BatchRunner(
		@Qualifier(BatchConfig.EXECUTOR)
		Executor executor, TaskScheduler scheduler, BatchRunLogService logService, Clock clock) {
		this.executor = executor;
		this.scheduler = scheduler;
		this.logService = logService;
		this.clock = clock;
	}

	/**
	 * 잠금을 얻으면 {@code work}를 뒤에서 시작한다. 작업 안의 이력 기록은 {@code work}가 받은 {@link BatchRunContext}로 한다.
	 *
	 * @param job 실행 요청의 대표 작업
	 * @param baseDate 목표 거래일(초기 적재는 적재 시작일)
	 */
	public BatchStartResult start(BatchJob job, LocalDate baseDate, BatchWork work) {
		BatchRun run = new BatchRun(job, baseDate, clock.instant());
		while (!current.compareAndSet(null, run)) {
			BatchRun running = current.get();
			if (running != null) {
				return new BatchStartResult.AlreadyRunning(running);
			}
			// 확인과 획득 사이에 잠금이 풀렸다. 다시 얻어 본다
		}
		try {
			executor.execute(() -> runHoldingLock(run, work));
		} catch (RuntimeException e) {
			current.set(null);
			throw e;
		}
		return new BatchStartResult.Started(run);
	}

	/** 지금 잠금을 가진 실행. 없으면 비어 있다 */
	public Optional<BatchRun> running() {
		return Optional.ofNullable(current.get());
	}

	private void runHoldingLock(BatchRun run, BatchWork work) {
		BatchRunContext context = new BatchRunContext(logService);
		ScheduledFuture<?> heartbeat = null;
		try {
			heartbeat = scheduler.scheduleAtFixedRate(context::touchHeartbeat,
				clock.instant().plus(HEARTBEAT_INTERVAL), HEARTBEAT_INTERVAL);
			work.run(context);
		} catch (RuntimeException e) {
			log.error("배치 작업 예외로 중단: job={}, baseDate={}", run.job(), run.baseDate(), e);
			recordInterrupted(context, e);
		} catch (Error e) {
			recordInterrupted(context, e);
			throw e;
		} finally {
			if (heartbeat != null) {
				heartbeat.cancel(false);
			}
			current.set(null);
		}
	}

	/**
	 * 이 실행이 끝내지 못한 RUNNING 이력을 FAILED로 남긴다. 사유에는 예외 종류만 남긴다. 예외 메시지에는 DB가 넣은 원본 값(종목코드·종목명·수치)이
	 * 있을 수 있고, 이력의 사유는 ADMIN 상태 조회로 나가기 때문이다(Issue #240). 메시지는 위의 오류 로그에 있다. 기록하지 못한 시도는 오류 로그에
	 * 시도(작업·기준일·시작 시각)와 원래 사유를 남기고, 잠금은 풀어야 하므로 예외를 삼킨다. 그 행은 다음 서버 시작 복구나 같은 키의 재실행 때 정리된다.
	 */
	private void recordInterrupted(BatchRunContext context, Throwable cause) {
		String reason = "작업 예외로 중단: " + cause.getClass().getSimpleName();
		try {
			context.failOpenAttempts(reason);
		} catch (RuntimeException e) {
			log.error("배치 작업 예외를 이력에 남기지 못했다: reason={}", reason, e);
		}
	}
}
