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
	EMBEDDING,
	/** ETF 소식: 기업 연결표 동기화(매주 월요일). 기준일은 실행한 한국 날짜다(data-pipeline.md 'ETF 소식 수집') */
	UPDATE_COMPANY_SYNC,
	/** ETF 소식: DART 공시 수집. 하루 세 번 같은 행을 갱신한다 */
	DART_COLLECT,
	/** ETF 소식: SEC 공시 수집. DART 공시 수집 바로 뒤에 돈다 */
	SEC_COLLECT,
	/** ETF 소식: 기준금리(ECOS). 18:00 공시 수집 바로 뒤에 돈다 */
	BOK_RATE,
	/** ETF 소식: 소식 해설 생성·검사. 공시 수집 바로 뒤와 수동 다시 만들기에서 돈다 */
	UPDATE_EXPLAIN,
	/** ETF 소식: 보관 정리(매일 03:00). 발표일에서 90일이 지난 원문 발췌와 해설을 지운다 */
	UPDATE_CLEANUP
}
