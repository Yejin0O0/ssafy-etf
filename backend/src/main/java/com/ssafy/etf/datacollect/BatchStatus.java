package com.ssafy.etf.datacollect;

/**
 * 배치 작업 상태 (data-pipeline.md 작업 상태와 복구). 데이터 지연 여부는 이 상태와 따로 판단한다.
 */
public enum BatchStatus {
	RUNNING,
	SUCCESS,
	/** ETFro 실패 종목이 1% 초과이거나 임베딩 실패 종목이 남음 */
	PARTIAL,
	FAILED
}
