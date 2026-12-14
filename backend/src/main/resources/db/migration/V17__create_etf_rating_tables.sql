-- ETF 평가 (ERD 5절, MVP-D08·D09, Issue #238)
-- 번호는 V15(PR #234) 다음이다.

-- 회원의 평가. (회원, 종목코드) 하나가 한 행이고 '평가 없음'은 행이 없는 상태다(취소하면 행을 지운다).
-- 탈퇴하면 함께 지워 집계에서 뺀다. ETF가 상장폐지돼도 행은 지우지 않는다(새 평가만 받지 않는다)
CREATE TABLE etf_rating (
	member_id  BIGINT      NOT NULL,
	etf_ticker VARCHAR(6)  NOT NULL,
	rating     VARCHAR(10) NOT NULL,
	created_at DATETIME(6) NOT NULL,
	updated_at DATETIME(6) NOT NULL,
	PRIMARY KEY (member_id, etf_ticker),
	CONSTRAINT fk_etf_rating_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
	CONSTRAINT fk_etf_rating_etf FOREIGN KEY (etf_ticker) REFERENCES etf (ticker),
	CONSTRAINT ck_etf_rating_value CHECK (rating IN ('LIKE', 'DISLIKE'))
);

-- 집계는 ETF별 평가를 센다. 기본키는 회원이 앞이라 종목코드로 찾는 인덱스를 따로 둔다
CREATE INDEX ix_etf_rating_etf_ticker ON etf_rating (etf_ticker);

-- 시연용 예시 평가. ETF별 개수로 두고, 집계할 때 실제 평가 수에 더해 N과 5명 기준에 넣는다.
-- 이 테이블에 행이 있는 ETF는 '시연용 예시 평가 포함'을 표시한다. 시드로 넣는다
CREATE TABLE etf_rating_demo (
	etf_ticker    VARCHAR(6) NOT NULL,
	like_count    INT        NOT NULL,
	dislike_count INT        NOT NULL,
	PRIMARY KEY (etf_ticker),
	CONSTRAINT fk_etf_rating_demo_etf FOREIGN KEY (etf_ticker) REFERENCES etf (ticker),
	CONSTRAINT ck_etf_rating_demo_counts CHECK (like_count >= 0 AND dislike_count >= 0)
);
