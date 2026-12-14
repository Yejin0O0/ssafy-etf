-- 구성 공개 범위와 최근 12개월 분배율 (ERD 7절, field-mapping.md 구성종목·분배금 절, MVP-D03·D06, Issue #250)
--
-- ETFro 종목 응답의 값을 기본 속성으로 둔다. 결측·형식 오류는 NULL(미확인)이고, 숫자 0은 0이다.
-- - holdings_count: 운용사가 밝힌 전체 구성종목 수(holdings.count). 받은 구성종목 수(etf_holding 행)와 비교해 일부 공개를 가린다.
-- - holdings_disclosure_policy: 공개 범위(holdings.disclosure.policy) 원본 문자열. 'all'이 아니면 일부 공개다.
-- - distribution_rate: 최근 12개월 분배율. 퍼센트(distributions.ttm_distribute_rt_pct, V5 비율 저장 규칙).
-- 준비 테이블은 공개 테이블과 같은 구조를 유지한다(ADR 0030).
ALTER TABLE etf
	ADD COLUMN holdings_count             INT            NULL AFTER holdings_as_of,
	ADD COLUMN holdings_disclosure_policy VARCHAR(50)    NULL AFTER holdings_count,
	ADD COLUMN distribution_rate          DECIMAL(10, 6) NULL AFTER distribution_frequency;
ALTER TABLE etf_staging
	ADD COLUMN holdings_count             INT            NULL AFTER holdings_as_of,
	ADD COLUMN holdings_disclosure_policy VARCHAR(50)    NULL AFTER holdings_count,
	ADD COLUMN distribution_rate          DECIMAL(10, 6) NULL AFTER distribution_frequency;
