-- 위험 수준 계산에 필요한 칼럼 (ERD 7·8절, risk-level.md 1-1·1-4, Issue #230)
--
-- 1. 수집 이력에 종목코드를 알 수 없어 제외한 KRX 행 수를 따로 남긴다.
--    상장일 없는 ETF의 신규 상장 판정(risk-level.md 1-1)이 거래일별 관측 가능 여부에 쓴다.
--    fail_count와 ④ 행 수의 차이로 추정하지 않는다(중복 종목코드는 한 종목이 여러 행으로 빠진다).
--    KRX_DAILY·KRX_BACKFILL만 채우고, 다른 작업과 이 칼럼을 더하기 전의 이력은 NULL(모름)이다.
ALTER TABLE batch_run_log
	ADD COLUMN unidentified_count INT NULL AFTER fail_count;

-- 2. 위험 수준을 계산할 때 실제로 쓴 가장 오래된·가장 최근 주간 종가의 날짜(risk-level.md 1-4).
--    같은 주간 구간의 이전 종가를 쓰면 calc_base_date와 weeks_used만으로 되살릴 수 없어 저장한다.
--    자산 분류 대체 기준이나 계산하지 못한 경우는 NULL이다.
--    준비 테이블은 공개 테이블과 같은 구조를 유지한다(ADR 0030).
ALTER TABLE etf_risk_level
	ADD COLUMN calc_period_start DATE NULL AFTER weeks_used,
	ADD COLUMN calc_period_end   DATE NULL AFTER calc_period_start;
ALTER TABLE etf_risk_level_staging
	ADD COLUMN calc_period_start DATE NULL AFTER weeks_used,
	ADD COLUMN calc_period_end   DATE NULL AFTER calc_period_start;
