-- 기준일별로 쌓는 테이블의 etf FK를 없앤다 (ERD 7절, ADR 0030 2026-12-12 개정, Issue #215)
-- 공개 전 신규 상장 종목은 etf_staging에만 있어, FK가 있으면 KRX 기준일 트랜잭션이 통째로 롤백된다.
-- 사용자 조회는 공개 테이블(etf, etf_current_price)을 읽으므로 공개 전 종목의 행은 보이지 않는다.
-- ticker 인덱스는 PK의 첫 칼럼이 대신하므로 FK만 지운다.
ALTER TABLE etf_price_daily DROP FOREIGN KEY fk_etf_price_daily_etf;
ALTER TABLE etf_holding_top10_snapshot DROP FOREIGN KEY fk_etf_holding_top10_snapshot_etf;
