package com.ssafy.etf.datacollect;

/**
 * 수집 이력({@code batch_run_log.job_name})에 남기는 배치 작업 (data-pipeline.md 수집 이력).
 */
public enum BatchJob {
	KRX_DAILY,
	ETFRO_DAILY,
	KRX_BACKFILL,
	/** 전체 진행 한 줄. 기준일에는 적재 시작일을 넣는다 */
	INITIAL_LOAD,
	RISK_CALC,
	/** 목표 거래일의 시세·상품 정보 공개. 개별 작업의 성공과 구분한다 */
	DAILY_PUBLISH,
	EMBEDDING
}
