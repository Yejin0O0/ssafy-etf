-- 관심 ETF (ERD 4절, MVP-W01·W02, Issue #40)
-- - (회원, 종목코드) 하나가 한 행이다. 해제하면 행을 지우고, 다시 추가하면 새 created_at이다.
-- - 회원당 30개는 서버가 member 행을 잠그고 개수를 세서 확인한다(BE 컨벤션 동시성).
-- - 탈퇴하면 함께 지운다. ETF가 상장폐지돼도 etf 행은 지우지 않으므로 남는다.
CREATE TABLE interest_etf (
	member_id  BIGINT      NOT NULL,
	etf_ticker VARCHAR(6)  NOT NULL,
	created_at DATETIME(6) NOT NULL,
	PRIMARY KEY (member_id, etf_ticker),
	CONSTRAINT fk_interest_etf_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
	CONSTRAINT fk_interest_etf_etf FOREIGN KEY (etf_ticker) REFERENCES etf (ticker)
);
