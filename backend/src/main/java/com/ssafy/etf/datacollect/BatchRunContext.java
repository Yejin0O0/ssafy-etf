package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 실행 하나가 남기는 수집 이력. 이 실행이 시작하고 아직 끝내지 않은 시도만 heartbeat를 갱신하고, 실행이 예외로 끝나면 그 시도만
 * {@code FAILED}로 남긴다. 다른 실행이 남긴 {@code RUNNING} 행은 건드리지 않는다(서버 시작 때의 일괄 복구는 따로다).
 * 초기 적재처럼 전체 진행 행과 기준일별 행을 함께 열어 둘 수 있다.
 */
public final class BatchRunContext {

	private final BatchRunLogService logService;

	/** heartbeat 스레드도 읽는다 */
	private final Set<BatchAttempt> openAttempts = ConcurrentHashMap.newKeySet();

	BatchRunContext(BatchRunLogService logService) {
		this.logService = logService;
	}

	/** 작업을 RUNNING으로 남긴다. 재실행이면 같은 행을 다시 시작한다 */
	public BatchAttempt start(BatchJob job, LocalDate baseDate) {
		BatchAttempt attempt = logService.start(job, baseDate);
		openAttempts.add(attempt);
		return attempt;
	}

	/** 이 실행이 시작한 시도를 결과와 함께 끝낸다 */
	public void finish(BatchAttempt attempt, BatchResult result) {
		if (!openAttempts.contains(attempt)) {
			throw new IllegalStateException("이 실행이 시작하지 않았거나 이미 끝낸 시도다: " + attempt);
		}
		logService.finish(attempt, result);
		openAttempts.remove(attempt);
	}

	/**
	 * 지금 트랜잭션 안에서 시도를 결과와 함께 끝낸다. 이력 갱신은 데이터와 함께 커밋되거나 함께 롤백된다. 시도를 열린 목록에서 빼는 일은 커밋이
	 * 끝난 뒤에 한다. 커밋이 실패하면 시도가 열린 채 남아 호출한 쪽이 {@link #finish}로 FAILED를 남기거나, 실행 예외 처리가 FAILED로 남긴다.
	 */
	void finishInTransaction(BatchAttempt attempt, BatchResult result) {
		if (!openAttempts.contains(attempt)) {
			throw new IllegalStateException("이 실행이 시작하지 않았거나 이미 끝낸 시도다: " + attempt);
		}
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			throw new IllegalStateException("트랜잭션 밖에서는 커밋 뒤 정리를 걸 수 없다: " + attempt);
		}
		logService.finish(attempt, result);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				openAttempts.remove(attempt);
			}
		});
	}

	public void recordFailedItem(BatchJob job, LocalDate baseDate, String ticker, BatchErrorType errorType,
		String errorMessage) {
		logService.recordFailedItem(job, baseDate, ticker, errorType, errorMessage);
	}

	/** 다시 받아 성공한 종목을 실패 종목에서 지운다 */
	public void clearFailedItem(BatchJob job, LocalDate baseDate, String ticker) {
		logService.clearFailedItem(job, baseDate, ticker);
	}

	void touchHeartbeat() {
		logService.touchHeartbeat(List.copyOf(openAttempts));
	}

	/**
	 * 끝내지 못한 시도를 모두 FAILED로 남긴다. 한 시도의 기록이 실패해도 나머지 시도는 끝까지 기록한다.
	 * 기록하지 못한 시도가 있으면 모두 처리한 뒤 그 시도(작업·기준일·시작 시각)를 담은 예외를 던진다. 그 행은 RUNNING으로 남고,
	 * 다음 서버 시작 복구(서버 종료로 중단)나 같은 키의 재실행 때 정리된다.
	 */
	void failOpenAttempts(String reason) {
		List<BatchAttempt> unrecorded = new ArrayList<>();
		List<RuntimeException> causes = new ArrayList<>();
		for (BatchAttempt attempt : List.copyOf(openAttempts)) {
			try {
				logService.fail(attempt, reason);
				openAttempts.remove(attempt);
			} catch (RuntimeException e) {
				unrecorded.add(attempt);
				causes.add(e);
			}
		}
		if (!causes.isEmpty()) {
			IllegalStateException failure = new IllegalStateException("실패 기록을 남기지 못한 시도: " + unrecorded);
			causes.forEach(failure::addSuppressed);
			throw failure;
		}
	}
}
