-- ETF 데이터 테이블 (ERD 7절, 8절의 publish_state, ADR 0030, Issue #28)
-- 테이블만 만든다. 데이터는 배치·더미 데이터가 넣는다.
--
-- 저장 규칙
-- - ticker: 종목코드 6자리 문자열. 앞자리 0과 영문을 보존한다(post.etf_ticker와 같은 VARCHAR(6)).
-- - 결측은 NULL이다. 원본의 키 없음·null·빈 문자열을 0이나 빈 문자열로 바꾸지 않는다(field-mapping.md 공통 결측 규칙).
-- - 원 단위 금액: KRX 값(정수)은 BIGINT, ETFro 값(정수 보장 확인 전)은 DECIMAL(20,2).
-- - 비율: 원본 퍼센트 값을 그대로 DECIMAL(10,6)에 둔다(예: 0.05% → 0.050000). 소수 비율로 바꾸는 일은 BE가
--   API 응답을 만들 때 한 번만 한다(÷100). 칼럼 주석에 '퍼센트'라고 적은 칼럼이 이 규칙을 따른다.
--   위험 수준의 volatility만 소수 비율이다(risk-level.md, 예: 0.1809).
-- - 시각(DATETIME)은 UTC로 앱의 Clock 값을 넣는다. 거래일 기준일은 한국 날짜 그대로 DATE다.
-- - 분류·상태 코드는 VARCHAR에 코드의 enum 이름을 넣는다.
--
-- 공개본 (ADR 0030)
-- - 기준일별로 쌓는 etf_price_daily·etf_holding_top10_snapshot은 준비 테이블이 없다.
--   조회는 base_date <= publish_state.published_base_date로 거른다.
-- - 덮어쓰거나 upsert하는 6개 테이블은 <테이블>_staging을 둔다. CREATE TABLE ... LIKE로 만들어 칼럼·키·인덱스·CHECK가
--   공개 테이블과 같고, FK는 복사되지 않는다(새 종목이 아직 etf에 없다).
-- - etf_embedding은 공개와 따로 돌아 준비 테이블이 없다.

-- ETF 기본 정보. 행을 지우지 않는다(상장폐지는 상태와 날짜만 바꾼다)
CREATE TABLE etf (
	ticker                   VARCHAR(6)     NOT NULL,
	-- KRX ISU_NM
	name                     VARCHAR(200)   NOT NULL,
	isin                     VARCHAR(12)    NULL,
	issuer                   VARCHAR(100)   NULL,
	listed_date              DATE           NULL,
	-- KRX IDX_IND_NM, ETFro index_name. 다르면 둘 다 둔다
	index_name_krx           VARCHAR(200)   NULL,
	index_name_etfro         VARCHAR(200)   NULL,
	-- 서비스 분류(classification.md). NULL은 미확인
	asset_class              VARCHAR(20)    NULL,
	region                   VARCHAR(20)    NULL,
	-- 테마 코드 JSON 배열. 걸리지 않으면 []
	themes                   JSON           NULL,
	is_market_representative BOOLEAN        NULL,
	is_short_term_cash       BOOLEAN        NULL,
	-- 국내는 NULL(해당 없음)
	currency_hedged          BOOLEAN        NULL,
	-- 추종 배수(ETFro classification.yield_multiple). 예: 1, 2, -1
	yield_multiple           DECIMAL(5, 2)  NULL,
	-- 분류 계산에 쓴 ETFro 원본
	asset_path               VARCHAR(200)   NULL,
	market_path              VARCHAR(200)   NULL,
	theme_code               VARCHAR(10)    NULL,
	-- 분배 주기 코드(GLOSSARY 분배 주기). NULL은 정보 미확인
	distribution_frequency   VARCHAR(20)    NULL,
	-- 기간 수익률. 퍼센트(ETFro returns_pct)
	return_1m                DECIMAL(10, 6) NULL,
	return_3m                DECIMAL(10, 6) NULL,
	return_1y                DECIMAL(10, 6) NULL,
	return_2y                DECIMAL(10, 6) NULL,
	etfro_as_of              DATE           NULL,
	etfro_last_success_date  DATE           NULL,
	-- 구성종목(etf_holding) 기준일
	holdings_as_of           DATE           NULL,
	listing_status           VARCHAR(10)    NOT NULL,
	-- KRX 목록에서 빠지기 시작한 날(2거래일 유예용)
	missing_since            DATE           NULL,
	delisted_detected_on     DATE           NULL,
	delisted_on              DATE           NULL,
	created_at               DATETIME(6)    NOT NULL,
	updated_at               DATETIME(6)    NOT NULL,
	PRIMARY KEY (ticker),
	CONSTRAINT ck_etf_listing_status CHECK (listing_status IN ('LISTED', 'DELISTED'))
);

-- KRX 일별 시세. 기준일별로 쌓는다. 검증에서 제외한 종목은 행을 만들지 않는다
CREATE TABLE etf_price_daily (
	ticker        VARCHAR(6)     NOT NULL,
	base_date     DATE           NOT NULL,
	close_price   BIGINT         NOT NULL,
	change_price  BIGINT         NULL,
	-- 등락률. 퍼센트(KRX FLUC_RT)
	change_rate   DECIMAL(10, 6) NULL,
	open_price    BIGINT         NULL,
	high_price    BIGINT         NULL,
	low_price     BIGINT         NULL,
	-- 거래량(좌)
	volume        BIGINT         NULL,
	trade_value   BIGINT         NULL,
	market_cap    BIGINT         NULL,
	-- 공시 순자산
	net_assets    BIGINT         NULL,
	-- NAV는 원 단위 소수가 있다
	nav           DECIMAL(15, 2) NULL,
	-- 상장좌수(좌)
	listed_shares BIGINT         NULL,
	collected_at  DATETIME(6)    NOT NULL,
	PRIMARY KEY (ticker, base_date),
	-- 기준일 하나를 통째로 읽거나 지우는 작업(공개·재수집)용
	KEY idx_etf_price_daily_base_date (base_date),
	CONSTRAINT fk_etf_price_daily_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 종목별 가장 최근 실제 시세. 공개할 때 다시 만든다. 목록 정렬·표시가 읽는다
CREATE TABLE etf_current_price (
	ticker          VARCHAR(6)     NOT NULL,
	price_base_date DATE           NOT NULL,
	close_price     BIGINT         NOT NULL,
	-- 퍼센트. 종가 미갱신이면 NULL
	change_rate     DECIMAL(10, 6) NULL,
	-- 종가 미갱신이면 NULL
	trade_value     BIGINT         NULL,
	net_assets      BIGINT         NULL,
	-- 종가 미갱신(가격 기준일이 공개 기준일보다 오래됨)
	is_stale        BOOLEAN        NOT NULL,
	PRIMARY KEY (ticker),
	CONSTRAINT fk_etf_current_price_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 보수. 덮어쓴다. 모두 퍼센트(ETFro fees_pct)
CREATE TABLE etf_fee (
	ticker       VARCHAR(6)     NOT NULL,
	-- 총보수(fees_pct.ter_excluding_other_costs)
	total_fee    DECIMAL(10, 6) NULL,
	-- 합성총보수(fees_pct.ter)
	ter          DECIMAL(10, 6) NULL,
	trading_cost DECIMAL(10, 6) NULL,
	-- 세부 보수 항목 {"운용보수": 0.05, ...}. 값은 퍼센트
	components   JSON           NULL,
	as_of        DATE           NULL,
	PRIMARY KEY (ticker),
	CONSTRAINT fk_etf_fee_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 보수 변경 이벤트. 바뀐 날 한 행, 지우지 않는다. 값은 etf_fee 칼럼을 담은 JSON(퍼센트)
CREATE TABLE etf_fee_change (
	id           BIGINT      NOT NULL AUTO_INCREMENT,
	ticker       VARCHAR(6)  NOT NULL,
	base_date    DATE        NOT NULL,
	-- 처음 수집한 종목은 NULL
	before_value JSON        NULL,
	after_value  JSON        NOT NULL,
	created_at   DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	KEY idx_etf_fee_change_ticker_date (ticker, base_date),
	CONSTRAINT fk_etf_fee_change_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 전체 구성종목. 종목마다 통째로 덮어쓴다. 기준일은 etf.holdings_as_of
-- 현금·파생 행은 code가 비어 있을 수 있어 순위(holding_rank)를 키로 쓴다. rank는 MySQL 예약어라 쓰지 않는다
CREATE TABLE etf_holding (
	ticker                VARCHAR(6)     NOT NULL,
	holding_rank          INT            NOT NULL,
	name                  VARCHAR(200)   NULL,
	name_ko               VARCHAR(200)   NULL,
	symbol                VARCHAR(30)    NULL,
	code                  VARCHAR(20)    NULL,
	market                VARCHAR(50)    NULL,
	-- 구성 비중. 퍼센트(weight_pct, 현금·선물을 뺀 평가금액 기준)
	weight                DECIMAL(10, 6) NULL,
	-- 평가금액(원, ETFro evaluation_price)
	evaluation_amount     DECIMAL(20, 2) NULL,
	-- 1CU당 수량(unit1_cu_stocks)
	unit_per_cu           DECIMAL(20, 4) NULL,
	is_cash_or_derivative BOOLEAN        NOT NULL,
	PRIMARY KEY (ticker, holding_rank),
	CONSTRAINT fk_etf_holding_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 상위 10종목 기준일별 스냅샷(비중 추이·편입·편출 감지). 가장 큰 테이블(하루 약 1.2만 행)
CREATE TABLE etf_holding_top10_snapshot (
	ticker       VARCHAR(6)     NOT NULL,
	base_date    DATE           NOT NULL,
	holding_rank INT            NOT NULL,
	name         VARCHAR(200)   NULL,
	code         VARCHAR(20)    NULL,
	-- 퍼센트
	weight       DECIMAL(10, 6) NULL,
	PRIMARY KEY (ticker, base_date, holding_rank),
	KEY idx_etf_holding_top10_snapshot_base_date (base_date),
	CONSTRAINT fk_etf_holding_top10_snapshot_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 분배금. (ticker, record_date)로 upsert한다. ETFro 최근 목록에서 빠진 과거 건은 지우지 않는다
CREATE TABLE etf_distribution (
	ticker           VARCHAR(6)     NOT NULL,
	-- 지급기준일(payment_ymd)
	record_date      DATE           NOT NULL,
	-- 실지급일(actual_ymd)
	pay_date         DATE           NULL,
	-- 주당 분배금(원)
	amount_per_share DECIMAL(20, 2) NULL,
	updated_at       DATETIME(6)    NOT NULL,
	PRIMARY KEY (ticker, record_date),
	CONSTRAINT fk_etf_distribution_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 위험 수준(risk-level.md). 수집 뒤 계산해 덮어쓴다. 계산할 수 없으면 risk_level이 NULL이고 사유를 둔다
CREATE TABLE etf_risk_level (
	ticker         VARCHAR(6)    NOT NULL,
	-- 1~6. 1이 가장 위험하다
	risk_level     TINYINT       NULL,
	-- 연환산 변동성 σ. 소수 비율, 넷째 자리 반올림(예: 0.1809)
	volatility     DECIMAL(6, 4) NULL,
	calc_base_date DATE          NOT NULL,
	-- 표준/대체 기준 코드
	method         VARCHAR(20)   NULL,
	-- 계산에 쓴 주간 수익률 개수
	weeks_used     SMALLINT      NULL,
	missing_reason VARCHAR(50)   NULL,
	PRIMARY KEY (ticker),
	CONSTRAINT ck_etf_risk_level_range CHECK (risk_level BETWEEN 1 AND 6),
	CONSTRAINT fk_etf_risk_level_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 임베딩(ADR 0024). 갱신에 실패하면 마지막 성공 값을 유지한다
CREATE TABLE etf_embedding (
	ticker     VARCHAR(6)   NOT NULL,
	-- float32 배열(little-endian)
	vector     BLOB         NOT NULL,
	input_text TEXT         NOT NULL,
	-- input_text의 SHA-256 hex
	text_hash  CHAR(64)     NOT NULL,
	model      VARCHAR(100) NOT NULL,
	created_at DATETIME(6)  NOT NULL,
	PRIMARY KEY (ticker),
	CONSTRAINT fk_etf_embedding_etf FOREIGN KEY (ticker) REFERENCES etf (ticker)
);

-- 준비 테이블(ADR 0030). LIKE는 FK를 복사하지 않는다
CREATE TABLE etf_staging LIKE etf;
CREATE TABLE etf_current_price_staging LIKE etf_current_price;
CREATE TABLE etf_fee_staging LIKE etf_fee;
CREATE TABLE etf_holding_staging LIKE etf_holding;
CREATE TABLE etf_distribution_staging LIKE etf_distribution;
CREATE TABLE etf_risk_level_staging LIKE etf_risk_level;

-- 공개 기준일(ERD 8절). 한 행(id = 1)만 둔다. 전체 공개가 성공하면 공개 트랜잭션 안에서 upsert한다
CREATE TABLE publish_state (
	id                  TINYINT     NOT NULL,
	published_base_date DATE        NOT NULL,
	published_at        DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	CONSTRAINT ck_publish_state_single_row CHECK (id = 1)
);
