-- 지표 이벤트 정리 (MVP-T11 보충, Issue #166)
-- 기록한 지 90일이 지난 행(created_at <= 기준)을 이 인덱스로 범위만 읽어 지운다.
-- 정리 DELETE가 테이블 전체를 훑으며 잠가 이벤트 기록 INSERT를 기다리게 하지 않도록 둔다.
ALTER TABLE event_log
	ADD KEY idx_event_log_created (created_at);
