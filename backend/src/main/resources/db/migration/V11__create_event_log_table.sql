-- 지표 이벤트 (ERD 3-2, MVP-T11, Issue #150)
-- - event_type: test_start(테스트 시작), result_reached(결과 도달), share_click(공유 클릭), share_view(공유 화면 조회),
--   candidate_click(ETF 후보 클릭)
-- - attempt_id는 시작·결과 도달에만 채워 UNIQUE(attempt_id, event_type)로 시도마다 한 번만 남긴다.
--   나머지는 한 시도에서 여러 번 생길 수 있어 비워 둔다(NULL은 UNIQUE에 걸리지 않는다).
-- - ref는 공유 링크의 유입 채널(share/copy), share_channel은 공유 클릭의 공유 방식(share/copy)이다.
-- - 회원 ID를 두지 않는다(사람 단위로 묶지 않고 공유자를 추적하지 않음). 프로젝트 기간 동안 지우지 않는다
CREATE TABLE event_log (
	id            BIGINT      NOT NULL AUTO_INCREMENT,
	event_type    VARCHAR(20) NOT NULL,
	attempt_id    CHAR(36)    NULL,
	entry_path    VARCHAR(10) NULL,
	ref           VARCHAR(10) NULL,
	share_channel VARCHAR(10) NULL,
	etf_ticker    VARCHAR(6)  NULL,
	created_at    DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_event_log_attempt_event (attempt_id, event_type),
	-- 지표 집계는 종류와 기간으로 읽는다
	KEY idx_event_log_event_created (event_type, created_at)
);
