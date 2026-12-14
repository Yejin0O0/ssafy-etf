package com.ssafy.etf.datacollect;

/**
 * 공통 실행 잠금을 잡은 실행의 종류 (Issue #240). 수동 실행 요청의 응답과 상태 조회의 현재 실행에 쓴다.
 */
public enum BatchRunType {
	/** 일상 수집. 대표 작업은 {@code DAILY_PUBLISH}이고 기준일은 목표 거래일이다 */
	DAILY_COLLECTION,
	/** 초기 적재. 기준일은 적재 시작일이다 */
	INITIAL_LOAD;

	static BatchRunType of(BatchJob job) {
		return job == BatchJob.INITIAL_LOAD ? INITIAL_LOAD : DAILY_COLLECTION;
	}
}
