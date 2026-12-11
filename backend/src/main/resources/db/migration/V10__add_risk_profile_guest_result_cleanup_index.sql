-- 비회원 임시 결과 정리 (MVP-T12, ERD 3-1, Issue #126)
-- 미이전 행(claimed_at IS NULL AND created_at <= 기준)과 이전한 행(claimed_at <= 기준)을 이 인덱스 하나로 범위만 읽어 지운다.
-- 정리 DELETE가 테이블 전체를 잠가 비회원 제출의 INSERT를 기다리게 하지 않도록 둔다.
ALTER TABLE risk_profile_guest_result
	ADD KEY idx_risk_profile_guest_result_claimed_created (claimed_at, created_at);
