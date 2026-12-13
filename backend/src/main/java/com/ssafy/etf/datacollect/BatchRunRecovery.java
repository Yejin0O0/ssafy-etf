package com.ssafy.etf.datacollect;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * 서버가 켜질 때 이전 프로세스가 남긴 RUNNING 이력을 FAILED(서버 종료로 중단)로 바꾼다 (data-pipeline.md 동시 실행 방지).
 * 웹 서버와 스케줄러가 시작되기 전에 돌아 새 실행의 이력을 건드리지 않는다. 수집은 시작하지 않는다.
 * 배치 자동 실행 설정({@code etf.batch.enabled})과 무관하게 돈다.
 */
@Component
public class BatchRunRecovery implements SmartInitializingSingleton {

	private final BatchRunLogService logService;

	public BatchRunRecovery(BatchRunLogService logService) {
		this.logService = logService;
	}

	@Override
	public void afterSingletonsInstantiated() {
		logService.recoverInterruptedRuns();
	}
}
