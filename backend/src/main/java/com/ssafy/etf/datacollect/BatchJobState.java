package com.ssafy.etf.datacollect;

/**
 * 상태 조회에 보이는 작업 상태 (Issue #240, data-pipeline.md 작업 상태와 복구). 이력의 {@link BatchStatus}에 기록 없음({@code WAITING})을 더했다.
 */
public enum BatchJobState {
	/** 이 기준일의 이력이 아직 없다. {@code DAILY_PUBLISH}면 공개 대기 중이다 */
	WAITING,
	RUNNING,
	SUCCESS,
	PARTIAL,
	FAILED;

	static BatchJobState of(BatchStatus status) {
		return switch (status) {
			case RUNNING -> RUNNING;
			case SUCCESS -> SUCCESS;
			case PARTIAL -> PARTIAL;
			case FAILED -> FAILED;
		};
	}
}
