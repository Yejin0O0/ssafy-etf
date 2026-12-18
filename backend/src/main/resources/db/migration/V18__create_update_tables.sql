-- ETF 소식 테이블 (ERD 9절, requirements/updates.md UPD-01~07, data-pipeline.md 'ETF 소식 수집', Issue #346)
-- 이 기능의 테이블은 모두 여기서 만든다. 04(ETF 변화·기준금리)·05(해설)·06(조회 API)은 이 위에서 진행하고,
-- 같은 테이블용 마이그레이션 버전을 따로 만들지 않는다(버전 충돌 방지).
--
-- 저장 규칙
-- - source, update_type, status, target_kind, market, generator, field는 코드의 enum 이름을 넣는다.
-- - 시점 값(DATETIME)은 UTC로 앱의 Clock 값을 넣는다. 발표일·기준일·결정일은 한국 날짜 그대로 DATE다.

-- 기업 연결표. UPDATE_COMPANY_SYNC가 DART 고유번호 목록·SEC 티커–CIK 목록으로 upsert한다.
-- company_key: 국내는 본주 종목코드 6자리(우선주는 앞 5자리 + '0'으로 본주 행에 잇는다), 미국은 '.'을 '-'로 바꾼 티커.
-- 대상에서 빠져도 행을 지우지 않고 is_target만 끈다
CREATE TABLE update_company (
	id             BIGINT       NOT NULL AUTO_INCREMENT,
	market         VARCHAR(2)   NOT NULL,
	company_key    VARCHAR(20)  NOT NULL,
	-- DART 고유번호 8자리. 미국 기업은 NULL
	corp_code      VARCHAR(8)   NULL,
	-- SEC CIK(앞 0을 뺀 숫자 문자열). 국내 기업은 NULL
	cik            VARCHAR(10)  NULL,
	name           VARCHAR(200) NOT NULL,
	-- 공개된 구성종목으로 판정한 5% 이상 대상 여부(UPD-07 보충 '대상 기업')
	is_target      BOOLEAN      NOT NULL DEFAULT FALSE,
	-- 새로 대상이 되어 최근 7일 공시를 거슬러 받아야 한다
	needs_backfill BOOLEAN      NOT NULL DEFAULT FALSE,
	synced_at      DATETIME(6)  NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_update_company_market_key (market, company_key),
	CONSTRAINT ck_update_company_market CHECK (market IN ('KR', 'US'))
);

-- 수집 작업이 출처마다 대상 기업만 읽는다
CREATE INDEX ix_update_company_target ON update_company (market, is_target);

-- 소식 원본. UNIQUE(source, source_key)로 다시 수집해도 행이 늘지 않는다. 지우지 않는다
CREATE TABLE update_item (
	id               BIGINT        NOT NULL AUTO_INCREMENT,
	source           VARCHAR(10)   NOT NULL,
	-- DART 접수번호, SEC accession number, ETF 변화 '{유형}:{종목코드}:{기준일}', 기준금리 결정일
	source_key       VARCHAR(100)  NOT NULL,
	update_type      VARCHAR(20)   NOT NULL,
	title            VARCHAR(300)  NOT NULL,
	-- 발표일. 한국 날짜. 7일 판정과 정렬에 쓴다
	published_date   DATE          NOT NULL,
	-- SEC 접수 시각만(UTC). DART는 시각이 없어 NULL
	published_at     DATETIME(6)   NULL,
	source_url       VARCHAR(500)  NOT NULL,
	target_kind      VARCHAR(10)   NOT NULL,
	company_id       BIGINT        NULL,
	etf_ticker       VARCHAR(6)    NULL,
	-- DART 정정 공시가 잇는 원 공시. 잇지 못한 정정은 NULL이고 is_correction만 참이다
	corrects_item_id BIGINT        NULL,
	is_correction    BOOLEAN       NOT NULL DEFAULT FALSE,
	-- 템플릿 값(이전·이후 값, 금리, 금액, 날짜). 기업 공시는 NULL
	payload          JSON          NULL,
	-- COLLECTED, EXPLAINED, FALLBACK, HIDDEN, SKIPPED
	status           VARCHAR(10)   NOT NULL,
	attempt_count    INT           NOT NULL DEFAULT 0,
	-- 마지막 해설 실패 사유(검사 이름 또는 오류 종류). 원문·해설 내용은 넣지 않는다
	last_error       VARCHAR(200)  NULL,
	created_at       DATETIME(6)   NOT NULL,
	updated_at       DATETIME(6)   NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_update_item_source_key (source, source_key),
	CONSTRAINT fk_update_item_company FOREIGN KEY (company_id) REFERENCES update_company (id),
	CONSTRAINT fk_update_item_etf FOREIGN KEY (etf_ticker) REFERENCES etf (ticker),
	CONSTRAINT fk_update_item_corrects FOREIGN KEY (corrects_item_id) REFERENCES update_item (id),
	CONSTRAINT ck_update_item_target CHECK (
		(target_kind = 'COMPANY' AND company_id IS NOT NULL)
		OR (target_kind = 'ETF' AND etf_ticker IS NOT NULL)
		OR target_kind = 'MARKET')
);

-- 화면은 최근 7일 소식을 상태별로 발표일 순으로 읽는다(UPD-01~04)
CREATE INDEX ix_update_item_status_published ON update_item (status, published_date);
-- DART 정정 잇기는 같은 기업·같은 접수일의 원 공시를 찾는다
CREATE INDEX ix_update_item_company_published ON update_item (company_id, published_date);

-- 원문 발췌. 고치거나 요약하지 않은 원문 그대로(최대 5,000자). 발표일에서 90일이 지나면 지운다
CREATE TABLE update_source_text (
	update_item_id BIGINT      NOT NULL,
	text           TEXT        NOT NULL,
	-- text의 SHA-256 16진수
	text_hash      CHAR(64)    NOT NULL,
	created_at     DATETIME(6) NOT NULL,
	PRIMARY KEY (update_item_id),
	CONSTRAINT fk_update_source_text_item FOREIGN KEY (update_item_id) REFERENCES update_item (id)
);

-- 소식 해설. content는 해설 스키마(updates-content.md 5절)를 따른다. 다시 만들면 덮어쓴다. 발표일에서 90일이 지나면 지운다
CREATE TABLE update_explanation (
	update_item_id BIGINT       NOT NULL,
	content        JSON         NOT NULL,
	-- LLM, TEMPLATE
	generator      VARCHAR(10)  NOT NULL,
	-- LLM 해설만 채운다
	model          VARCHAR(100) NULL,
	prompt_version VARCHAR(50)  NULL,
	check_result   JSON         NULL,
	created_at     DATETIME(6)  NOT NULL,
	PRIMARY KEY (update_item_id),
	CONSTRAINT fk_update_explanation_item FOREIGN KEY (update_item_id) REFERENCES update_item (id)
);

-- ETF 기본 정보 변경 이력. etf_fee_change와 같은 방식이다. 공개 트랜잭션에서 공백 정리 뒤에도 바뀐 종목만 남긴다. 지우지 않는다
CREATE TABLE etf_info_change (
	id           BIGINT       NOT NULL AUTO_INCREMENT,
	ticker       VARCHAR(6)   NOT NULL,
	-- 목표 거래일
	base_date    DATE         NOT NULL,
	-- INDEX_NAME(index_name_krx), NAME(name)
	field        VARCHAR(20)  NOT NULL,
	before_value VARCHAR(200) NOT NULL,
	after_value  VARCHAR(200) NOT NULL,
	created_at   DATETIME(6)  NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_etf_info_change (ticker, base_date, field),
	CONSTRAINT fk_etf_info_change_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 출처별 마지막 성공 수집. 성공한 실행만 갱신한다(실패는 batch_run_log에만 남는다).
-- 이어 받기의 시작 날짜와 화면의 기준 시각(UPD-01)에 쓴다. ETF는 공개(DAILY_PUBLISH) 성공 시각이다
CREATE TABLE update_source_state (
	source            VARCHAR(10) NOT NULL,
	last_success_at   DATETIME(6) NOT NULL,
	-- 그 실행에서 받은 마지막 날짜(한국 날짜)
	last_success_date DATE        NOT NULL,
	PRIMARY KEY (source)
);

-- 금통위 통화정책방향 결정회의 일정. 사람이 해마다 시드로 넣는다. statement_url은 나중에 사람이 채운다
CREATE TABLE bok_rate_meeting (
	meeting_date  DATE         NOT NULL,
	statement_url VARCHAR(500) NULL,
	PRIMARY KEY (meeting_date)
);
