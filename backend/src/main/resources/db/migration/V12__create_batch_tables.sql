-- 배치 운영 테이블 (ERD 8절, data-pipeline.md 수집 이력·휴장일, Issue #179)
-- 테이블만 만든다. 이력은 배치가, 휴장일은 휴장일 시드가 넣는다.
--
-- 저장 규칙
-- - job_name, status, error_type은 코드의 enum 이름(BatchJob, BatchStatus, BatchErrorType)을 넣는다.
-- - base_date는 한국 거래일 날짜 그대로 DATE다. 시각(DATETIME)은 UTC로 앱의 Clock 값을 넣는다.
-- - 건수는 작업이 끝날 때 채운다. 실행 중이거나 세지 못했으면 NULL이다.

-- 수집 이력. (job_name, base_date)마다 한 행을 두고 재실행하면 같은 행을 갱신한다
CREATE TABLE batch_run_log (
	id            BIGINT        NOT NULL AUTO_INCREMENT,
	job_name      VARCHAR(20)   NOT NULL,
	-- INITIAL_LOAD는 적재 시작일을 넣는다
	base_date     DATE          NOT NULL,
	status        VARCHAR(10)   NOT NULL,
	total_count   INT           NULL,
	success_count INT           NULL,
	fail_count    INT           NULL,
	-- 재시도 표의 ①~⑤. 서버 종료 등 표에 없는 중단은 NULL이다
	error_type    VARCHAR(20)   NULL,
	error_message VARCHAR(1000) NULL,
	-- 같은 행을 다시 시작한 횟수. 처음 실행은 0이다
	retry_count   INT           NOT NULL DEFAULT 0,
	started_at    DATETIME(6)   NOT NULL,
	-- 실행 중 1분마다 갱신한다
	heartbeat_at  DATETIME(6)   NOT NULL,
	finished_at   DATETIME(6)   NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_batch_run_log_job_base_date (job_name, base_date)
);

-- 실패 종목. 종목별로 처리하는 작업(ETFro, 임베딩)이 쓴다. 다시 받아 성공하면 행을 지운다.
-- ④ 검증 제외와 임베딩 '생성 불가'는 확인용으로 남긴다
CREATE TABLE batch_failed_item (
	job_name      VARCHAR(20)   NOT NULL,
	base_date     DATE          NOT NULL,
	ticker        VARCHAR(6)    NOT NULL,
	error_type    VARCHAR(20)   NOT NULL,
	error_message VARCHAR(1000) NULL,
	created_at    DATETIME(6)   NOT NULL,
	PRIMARY KEY (job_name, base_date, ticker)
);

-- KRX 휴장일 시드. 초기 적재 시작일부터 시연 기간까지. 토·일요일은 넣지 않아도 거래일이 아니다
CREATE TABLE market_holiday (
	holiday_date DATE         NOT NULL,
	name         VARCHAR(100) NULL,
	PRIMARY KEY (holiday_date)
);
