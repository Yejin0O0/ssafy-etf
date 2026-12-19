-- 더미 ETF 목록·상세 데이터 (ADR 0030, ADR 0031, Issue #35). dummy 프로필에서만 적용된다
-- 실제 KRX·ETFro 값과 실제 종목명·종목코드를 쓰지 않는다. 종목코드는 실제 종목코드(숫자로 시작)와 겹치지 않게
-- 'D'와 숫자 5자리로 쓰고, 종목명·기초지수명·구성종목명에는 '더미'를 넣는다
-- 분류 값은 docs/data/classification.md 규칙에 맞게 직접 넣는다. 저장 코드는 docs/design/erd.md 7절을 따른다
-- 공개 테이블과 publish_state만 채운다. 준비 테이블(*_staging)은 비워 둔다
--
-- repeatable 마이그레이션이라 파일이 바뀌면 다시 적용된다. 다시 적용돼도 겹치지 않게
-- etf는 종목코드로 덮어쓰고(관심 ETF·게시글이 가리킬 수 있어 지우지 않는다), 나머지 공개 테이블은 더미 종목 행을 지우고 다시 넣는다
--
-- 날짜는 고정하지 않는다(Issue #241). dummy 프로필이 서버를 켤 때 그때의 기대 기준일과 직전 거래일 다섯 개를 placeholder
-- (trading_day_0~5)로 넘긴다(etf.flyway.trading-day-placeholders). 기대 기준일이 바뀐 뒤 켜면 placeholder 값이 바뀌어 체크섬이 달라지므로
-- Flyway가 이 파일을 다시 적용한다. 그래서 날이 지나도 AI 추천 카드가 5거래일 만료(ADR 0028)에 걸리지 않는다
--
-- 화면 경우별 종목
-- - 시장대표: D00001~D00006 / 테마: D00007~D00012, D00028, D00032 / 커버드콜(시장대표 경로지만 아님): D00026
-- - 레버리지·인버스: D00013(2배), D00014(-1배), D00015(-2배, 합성 H)
-- - 단기 자금용: D00017(단기 국공채), D00018(단기금리), D00019(MMF)
-- - 자산 유형·투자 지역: 채권 D00016·D00020(미국), 원자재 D00021·D00022(기타 해외), 부동산 D00023, 통화 D00024, 혼합 D00025, 기타 D00018
-- - 분배 주기: 월·분기·반기·연·없음·판단 불가(D00028), 정보 미확인(D00029)
-- - 결측: 분류·총보수·위험 수준 미확인(D00029), 구성 비중 미공개(D00030), 1년 수익률 해당 없음(D00028, 상장 1년 미만),
--   위험 수준 확인 중(D00022)
-- - 종가 미갱신: D00031(상장 상태, 2거래일 전 시세가 마지막) / 상장폐지: D00032(폐지일 있음), D00033(폐지일 미확인)
-- - 비교 후보(CMP-03). 구성종목 코드는 종목명마다 하나다
--   같은 지수: D00003·D00004 / 같은 지수지만 추종 배수가 달라 빠짐: D00001·D00013(2배)·D00014(-1배)
--   주요 종목 겹침: D00001·D00030(5개), D00001·D00025(딱 3개), D00007·D00010·D00011(반도체 10개), D00003·D00005·D00006(10개)
--   2개만 겹쳐 후보 아님: D00001·D00002(세 번째 같은 종목은 D00002의 11위라 세지 않는다)
--   겹치는 ETF 없음: 채권·단기 자금 D00016~D00020, 원자재 D00021·D00022, 부동산 D00023, 통화 D00024

-- 날짜. @d0이 공개 기준일이고 @dN은 그 N거래일 전이다
SET @d0 = DATE '${trading_day_0}';
SET @d1 = DATE '${trading_day_1}';
SET @d2 = DATE '${trading_day_2}';
SET @d3 = DATE '${trading_day_3}';
SET @d4 = DATE '${trading_day_4}';
SET @d5 = DATE '${trading_day_5}';
-- 상장일은 처음 만든 공개 기준일(2026-12-07)에서 옮긴 주 수만큼 옮긴다. 요일과 상장 기간(1년 미만, 시세 이력 기간)이 그대로다
SET @shift_weeks = DATEDIFF(@d0, DATE '2026-12-07') DIV 7;
-- 시세 이력 시작일. 공개 기준일 157주 전 그 주의 월요일
SET @history_start = DATE_SUB(DATE_SUB(@d0, INTERVAL 157 WEEK), INTERVAL WEEKDAY(@d0) DAY);

DROP TEMPORARY TABLE IF EXISTS dummy_etf_seed;
DROP TEMPORARY TABLE IF EXISTS dummy_etf_market_seed;
DROP TEMPORARY TABLE IF EXISTS dummy_holding_group_seed;

-- 기본 정보와 분류 값
CREATE TEMPORARY TABLE dummy_etf_seed (
	ticker                   VARCHAR(6)    NOT NULL PRIMARY KEY,
	name                     VARCHAR(200)  NOT NULL,
	listed_date              DATE          NOT NULL,
	index_name               VARCHAR(200)  NOT NULL,
	asset_class              VARCHAR(20)   NULL,
	region                   VARCHAR(20)   NULL,
	themes                   JSON          NOT NULL,
	is_market_representative BOOLEAN       NULL,
	is_short_term_cash       BOOLEAN       NULL,
	currency_hedged          BOOLEAN       NULL,
	yield_multiple           DECIMAL(5, 2) NULL,
	asset_path               VARCHAR(200)  NULL,
	market_path              VARCHAR(200)  NULL,
	theme_code               VARCHAR(10)   NULL,
	distribution_frequency   VARCHAR(20)   NULL,
	return_1m                DECIMAL(10, 6) NULL,
	return_3m                DECIMAL(10, 6) NULL,
	return_1y                DECIMAL(10, 6) NULL,
	return_2y                DECIMAL(10, 6) NULL,
	listing_status           VARCHAR(10)   NOT NULL,
	delisted_on              DATE          NULL
);

INSERT INTO dummy_etf_seed
VALUES ('D00001', '더미 국내대표200', '2015-03-02', '더미 국내대표200 지수', 'STOCK', 'DOMESTIC', '[]', TRUE, FALSE, NULL, 1, '주식 > 시장대표 > 시장대표', '국내', '0101999', 'QUARTERLY', 2.1, 6.3, 18.4, 25.7, 'LISTED', NULL),
       ('D00002', '더미 국내중소형150', '2016-05-10', '더미 국내중소형150 지수', 'STOCK', 'DOMESTIC', '[]', TRUE, FALSE, NULL, 1, '주식 > 시장대표 > 시장대표', '국내', '0101999', 'ANNUAL', 1.2, 3.4, 9.8, 4.5, 'LISTED', NULL),
       ('D00003', '더미 미국대표500', '2019-08-20', '더미 미국대표500 지수', 'STOCK', 'US', '[]', TRUE, FALSE, FALSE, 1, '주식 > 시장대표 > 시장대표', '해외 > 미국', '0101999', 'QUARTERLY', 1.8, 5.2, 21.3, 48.9, 'LISTED', NULL),
       ('D00004', '더미 미국대표500(H)', '2019-08-20', '더미 미국대표500 지수', 'STOCK', 'US', '[]', TRUE, FALSE, TRUE, 1, '주식 > 시장대표 > 시장대표', '해외 > 미국', '0101999', 'QUARTERLY', 1.5, 4.1, 17.6, 39.2, 'LISTED', NULL),
       ('D00005', '더미 선진국대표', '2018-01-15', '더미 선진국대표 지수', 'STOCK', 'OTHER_OVERSEAS', '[]', TRUE, FALSE, FALSE, 1, '주식 > 시장대표 > 시장대표', '해외 > 선진국', '0101999', 'SEMI_ANNUAL', 0.9, 3.8, 14.2, 27.5, 'LISTED', NULL),
       ('D00006', '더미 신흥국대표(H)', '2017-06-01', '더미 신흥국대표 지수', 'STOCK', 'OTHER_OVERSEAS', '[]', TRUE, FALSE, TRUE, 1, '주식 > 시장대표 > 시장대표', '해외 > 신흥국', '0101999', 'ANNUAL', -1.4, 2.2, 8.7, 6.1, 'LISTED', NULL),
       ('D00007', '더미 반도체', '2012-04-02', '더미 반도체 지수', 'STOCK', 'DOMESTIC', '["반도체"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'ANNUAL', 4.8, 12.6, 35.2, 41.8, 'LISTED', NULL),
       ('D00008', '더미 인공지능', '2021-10-12', '더미 인공지능 지수', 'STOCK', 'DOMESTIC', '["AI·기술"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'ANNUAL', 3.6, 9.4, 28.1, 22.3, 'LISTED', NULL),
       ('D00009', '더미 2차전지', '2018-09-12', '더미 2차전지 지수', 'STOCK', 'DOMESTIC', '["2차전지"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'ANNUAL', -3.2, -8.5, -12.4, -30.6, 'LISTED', NULL),
       ('D00010', '더미 AI반도체', '2023-05-16', '더미 AI반도체 지수', 'STOCK', 'DOMESTIC', '["반도체", "AI·기술"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'NONE', 5.1, 14.2, 39.7, 52.4, 'LISTED', NULL),
       ('D00011', '더미 미국필라델피아반도체', '2021-08-10', '더미 미국필라델피아반도체 지수', 'STOCK', 'US', '["반도체"]', FALSE, FALSE, FALSE, 1, '주식 > 업종섹터 > 업종테마', '해외 > 미국', '0101999', 'QUARTERLY', 3.9, 11.8, 31.5, 63.2, 'LISTED', NULL),
       ('D00012', '더미 미국빅테크10', '2022-03-08', '더미 미국빅테크10 지수', 'STOCK', 'US', '["AI·기술"]', FALSE, FALSE, FALSE, 1, '주식 > 업종섹터 > 업종테마', '해외 > 미국', '0101999', 'NONE', 2.7, 8.9, 29.4, 71.8, 'LISTED', NULL),
       ('D00013', '더미 국내대표200레버리지', '2014-01-06', '더미 국내대표200 지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 2, '주식 > 시장대표 > 시장대표', '국내', '0301002', 'NONE', 4.0, 12.1, 33.5, 41.2, 'LISTED', NULL),
       ('D00014', '더미 국내대표200인버스', '2014-01-06', '더미 국내대표200 지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, -1, '주식 > 시장대표 > 시장대표', '국내', '0301004', 'NONE', -2.2, -6.0, -15.8, -22.4, 'LISTED', NULL),
       ('D00015', '더미 미국대표500인버스2X(합성 H)', '2020-11-03', '더미 미국대표500 선물지수', 'STOCK', 'US', '[]', FALSE, FALSE, TRUE, -2, '주식 > 시장대표 > 시장대표', '해외 > 미국', '0301004', 'NONE', -3.7, -9.9, -32.6, -55.1, 'LISTED', NULL),
       ('D00016', '더미 국고채3년', '2011-07-20', '더미 국고채3년 지수', 'BOND', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '채권 > 국공채 > 중기', '국내', '0102001', 'SEMI_ANNUAL', 0.2, 0.8, 3.1, 6.4, 'LISTED', NULL),
       ('D00017', '더미 단기채권', '2013-02-25', '더미 단기국공채 지수', 'BOND', 'DOMESTIC', '[]', FALSE, TRUE, NULL, 1, '채권 > 국공채 > 단기', '국내', '0102001', 'MONTHLY', 0.3, 0.8, 3.3, 6.8, 'LISTED', NULL),
       ('D00018', '더미 CD금리액티브', '2020-07-29', '더미 CD금리 지수', 'OTHER', 'DOMESTIC', '[]', FALSE, TRUE, NULL, 1, '기타 > 기타', '국내', '0108001', 'NONE', 0.3, 0.8, 3.4, 7.1, 'LISTED', NULL),
       ('D00019', '더미 머니마켓액티브', '2023-03-14', '더미 머니마켓 지수', 'OTHER', 'DOMESTIC', '[]', FALSE, TRUE, NULL, 1, '기타 > 기타', '국내', '0108002', 'MONTHLY', 0.3, 0.8, 3.2, 6.6, 'LISTED', NULL),
       ('D00020', '더미 미국국채10년(H)', '2021-04-06', '더미 미국국채10년 지수', 'BOND', 'US', '[]', FALSE, FALSE, TRUE, 1, '채권 > 국공채 > 장기', '해외 > 미국', '0102001', 'MONTHLY', -0.6, 1.2, 2.4, -1.8, 'LISTED', NULL),
       ('D00021', '더미 금현물', '2021-12-15', '더미 금현물 지수', 'COMMODITY', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '원자재 > 귀금속 > 금', '국내', '0201001', 'NONE', 1.9, 7.4, 24.8, 46.3, 'LISTED', NULL),
       ('D00022', '더미 원유선물(H)', '2016-12-27', '더미 원유선물 지수', 'COMMODITY', 'OTHER_OVERSEAS', '[]', FALSE, FALSE, TRUE, 1, '원자재 > 에너지 > 원유', '해외 > 기타', '0203001', 'NONE', -4.5, -2.1, -9.3, -14.7, 'LISTED', NULL),
       ('D00023', '더미 리츠부동산', '2020-08-07', '더미 리츠 지수', 'REAL_ESTATE', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '부동산 > 리츠', '국내', '0401001', 'MONTHLY', 0.7, 1.9, 5.6, 3.2, 'LISTED', NULL),
       ('D00024', '더미 미국달러선물', '2016-12-27', '더미 미국달러선물 지수', 'CURRENCY', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '통화 > 달러', '국내', '0501001', 'NONE', 0.4, 1.7, 4.2, 8.9, 'LISTED', NULL),
       ('D00025', '더미 자산배분혼합', '2019-03-19', '더미 주식채권혼합 지수', 'MIXED', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '혼합자산 > 주식혼합', '국내', '0601001', 'QUARTERLY', 0.8, 2.6, 7.9, 12.3, 'LISTED', NULL),
       ('D00026', '더미 미국배당커버드콜액티브', '2023-06-20', '더미 미국배당 지수', 'STOCK', 'US', '[]', FALSE, FALSE, FALSE, 1, '주식 > 시장대표 > 시장대표', '해외 > 미국', '0101999', 'MONTHLY', 0.6, 2.3, 9.1, 15.4, 'LISTED', NULL),
       ('D00027', '더미 국내고배당TR', '2022-01-11', '더미 국내고배당 지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '주식 > 전략 > 배당', '국내', '0101999', 'NONE', 1.5, 4.7, 16.2, 28.9, 'LISTED', NULL),
       ('D00028', '더미 전고체배터리', '2026-09-15', '더미 전고체배터리 지수', 'STOCK', 'DOMESTIC', '["2차전지"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'UNDETERMINED', 6.2, NULL, NULL, NULL, 'LISTED', NULL),
       ('D00029', '더미 분류미확인', '2026-01-05', '더미 분류미확인 지수', NULL, NULL, '[]', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'LISTED', NULL),
       ('D00030', '더미 비중미공개액티브', '2024-02-20', '더미 액티브 비교지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '주식 > 전략 > 액티브', '국내', '0101999', 'ANNUAL', 2.4, 5.9, 19.7, 26.1, 'LISTED', NULL),
       ('D00031', '더미 국내소비재', '2019-10-01', '더미 국내소비재 지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'ANNUAL', -0.8, 1.1, 4.3, -2.7, 'LISTED', NULL),
       ('D00032', '더미 메모리', '2018-05-08', '더미 메모리 지수', 'STOCK', 'DOMESTIC', '["반도체"]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'ANNUAL', -6.1, -15.3, -22.8, -35.4, 'DELISTED', @d3),
       ('D00033', '더미 국내바이오', '2017-11-14', '더미 국내바이오 지수', 'STOCK', 'DOMESTIC', '[]', FALSE, FALSE, NULL, 1, '주식 > 업종섹터 > 업종테마', '국내', '0101999', 'NONE', -7.4, -18.2, -29.5, -41.3, 'DELISTED', NULL);

UPDATE dummy_etf_seed SET listed_date = DATE_ADD(listed_date, INTERVAL @shift_weeks WEEK);

-- 시세·보수·위험 수준의 바탕값. 순자산총액은 억 원, 거래대금은 백만 원, 총보수는 퍼센트
-- 위험 수준과 변동성은 손으로 정한 값이다(시세 이력으로 다시 계산하지 않는다). 산출 방식과 주간 수익률 개수는
-- 아래 위험 수준 INSERT가 상장일과 시세 이력 기간으로 정한다
CREATE TEMPORARY TABLE dummy_etf_market_seed (
	ticker             VARCHAR(6)     NOT NULL PRIMARY KEY,
	last_price_date    DATE           NOT NULL,
	close_price        BIGINT         NOT NULL,
	net_assets_eok     BIGINT         NOT NULL,
	trade_value_mil    BIGINT         NOT NULL,
	total_fee          DECIMAL(10, 6) NULL,
	risk_level         TINYINT        NULL,
	volatility         DECIMAL(6, 4)  NULL,
	risk_missing_reason VARCHAR(50)   NULL
);

INSERT INTO dummy_etf_market_seed
VALUES ('D00001', @d0, 36450, 72000, 98000, 0.150, 2, 0.1820, NULL),
       ('D00002', @d0, 14200, 8500, 4200, 0.150, 2, 0.2105, NULL),
       ('D00003', @d0, 18900, 95000, 65000, 0.070, 3, 0.1420, NULL),
       ('D00004', @d0, 16200, 21000, 8800, 0.090, 3, 0.1395, NULL),
       ('D00005', @d0, 12850, 6300, 1500, 0.200, 3, 0.1288, NULL),
       ('D00006', @d0, 10450, 2100, 600, 0.350, 2, 0.1710, NULL),
       ('D00007', @d0, 41200, 15800, 52000, 0.450, 1, 0.3215, NULL),
       ('D00008', @d0, 15800, 5200, 18000, 0.500, 1, 0.3480, NULL),
       ('D00009', @d0, 9850, 11800, 41000, 0.450, 1, 0.4102, NULL),
       ('D00010', @d0, 13400, 7600, 27000, 0.490, 1, 0.3876, NULL),
       ('D00011', @d0, 22100, 18400, 31000, 0.490, 1, 0.3367, NULL),
       ('D00012', @d0, 17650, 9300, 14500, 0.490, 1, 0.2954, NULL),
       ('D00013', @d0, 23800, 19500, 145000, 0.640, 1, 0.3640, NULL),
       ('D00014', @d0, 4120, 9800, 62000, 0.640, 2, 0.1815, NULL),
       ('D00015', @d0, 3180, 2600, 9800, 0.680, 1, 0.3602, NULL),
       ('D00016', @d0, 104500, 42000, 3500, 0.050, 5, 0.0285, NULL),
       ('D00017', @d0, 106200, 28000, 2100, 0.050, 6, 0.0042, NULL),
       ('D00018', @d0, 54300, 78000, 8400, 0.020, 6, 0.0011, NULL),
       ('D00019', @d0, 103800, 31000, 5100, 0.050, 6, 0.0009, NULL),
       ('D00020', @d0, 9250, 8800, 2300, 0.150, 4, 0.0712, NULL),
       ('D00021', @d0, 18750, 12500, 9700, 0.190, 3, 0.1356, NULL),
       ('D00022', @d0, 6820, 1900, 3200, 0.690, NULL, NULL, 'CHECKING'),
       ('D00023', @d0, 4980, 3600, 900, 0.290, 3, 0.1123, NULL),
       ('D00024', @d0, 13650, 4800, 6600, 0.450, 4, 0.0805, NULL),
       ('D00025', @d0, 11320, 1700, 300, 0.250, 4, 0.0890, NULL),
       ('D00026', @d0, 10150, 14600, 21000, 0.390, 3, 0.1180, NULL),
       ('D00027', @d0, 15400, 3900, 1100, 0.290, 2, 0.1655, NULL),
       ('D00028', @d0, 11850, 850, 4600, 0.450, 1, NULL, NULL),
       ('D00029', @d0, 10300, 600, 250, NULL, NULL, NULL, NULL),
       ('D00030', @d0, 21900, 4300, 2800, 0.690, 2, 0.2210, NULL),
       ('D00031', @d2, 8930, 1200, 150, 0.400, 2, 0.1988, NULL),
       ('D00032', @d4, 7640, 900, 400, 0.450, 1, 0.3755, NULL),
       ('D00033', @d5, 5210, 700, 300, 0.450, 1, 0.4410, NULL);

DELETE FROM etf_current_price WHERE ticker LIKE 'D%';
DELETE FROM etf_price_daily WHERE ticker LIKE 'D%';
DELETE FROM etf_fee WHERE ticker LIKE 'D%';
DELETE FROM etf_holding WHERE ticker LIKE 'D%';
DELETE FROM etf_holding_top10_snapshot WHERE ticker LIKE 'D%';
DELETE FROM etf_distribution WHERE ticker LIKE 'D%';
DELETE FROM etf_risk_level WHERE ticker LIKE 'D%';
DELETE FROM etf_rating_demo WHERE etf_ticker LIKE 'D%';

-- ETFro 기준일은 1거래일 전, 마지막 성공 수집일은 공개 기준일. 상장폐지 종목은 마지막 시세일까지다
-- 상장폐지는 처음 빠진 거래일(마지막 시세일 다음 거래일)을 감지일로 둔다
INSERT INTO etf (ticker, name, isin, issuer, listed_date, index_name_krx, index_name_etfro, asset_class, region, themes,
                 is_market_representative, is_short_term_cash, currency_hedged, yield_multiple, asset_path, market_path,
                 theme_code, distribution_frequency, return_1m, return_3m, return_1y, return_2y, etfro_as_of,
                 etfro_last_success_date, holdings_as_of, listing_status, missing_since, delisted_detected_on,
                 delisted_on, created_at, updated_at)
SELECT *
FROM (SELECT s.ticker,
             s.name,
             NULL AS isin,
             IF(CAST(SUBSTRING(s.ticker, 2) AS SIGNED) % 2 = 1, '더미자산운용', '샘플더미운용') AS issuer,
             s.listed_date,
             s.index_name AS index_name_krx,
             IF(s.asset_path IS NULL, NULL, s.index_name) AS index_name_etfro,
             s.asset_class,
             s.region,
             s.themes,
             s.is_market_representative,
             s.is_short_term_cash,
             s.currency_hedged,
             s.yield_multiple,
             s.asset_path,
             s.market_path,
             s.theme_code,
             s.distribution_frequency,
             s.return_1m,
             s.return_3m,
             s.return_1y,
             s.return_2y,
             LEAST(@d1, m.last_price_date) AS etfro_as_of,
             IF(s.listing_status = 'DELISTED', m.last_price_date, @d0) AS etfro_last_success_date,
             LEAST(@d1, m.last_price_date) AS holdings_as_of,
             s.listing_status,
             IF(s.listing_status = 'DELISTED', next_day.base_date, NULL) AS missing_since,
             IF(s.listing_status = 'DELISTED', next_day.base_date, NULL) AS delisted_detected_on,
             s.delisted_on,
             TIMESTAMP(@d5) AS created_at,
             TIMESTAMP(@d0) AS updated_at
      FROM dummy_etf_seed s
      JOIN dummy_etf_market_seed m ON m.ticker = s.ticker
      LEFT JOIN (VALUES ROW (@d5, @d4),
                        ROW (@d4, @d3),
                        ROW (@d3, @d2),
                        ROW (@d2, @d1),
                        ROW (@d1, @d0)) AS next_day (prev_date, base_date)
             ON next_day.prev_date = m.last_price_date) AS d
ON DUPLICATE KEY UPDATE name                     = d.name,
                        isin                     = d.isin,
                        issuer                   = d.issuer,
                        listed_date              = d.listed_date,
                        index_name_krx           = d.index_name_krx,
                        index_name_etfro         = d.index_name_etfro,
                        asset_class              = d.asset_class,
                        region                   = d.region,
                        themes                   = d.themes,
                        is_market_representative = d.is_market_representative,
                        is_short_term_cash       = d.is_short_term_cash,
                        currency_hedged          = d.currency_hedged,
                        yield_multiple           = d.yield_multiple,
                        asset_path               = d.asset_path,
                        market_path              = d.market_path,
                        theme_code               = d.theme_code,
                        distribution_frequency   = d.distribution_frequency,
                        return_1m                = d.return_1m,
                        return_3m                = d.return_3m,
                        return_1y                = d.return_1y,
                        return_2y                = d.return_2y,
                        etfro_as_of              = d.etfro_as_of,
                        etfro_last_success_date  = d.etfro_last_success_date,
                        holdings_as_of           = d.holdings_as_of,
                        listing_status           = d.listing_status,
                        missing_since            = d.missing_since,
                        delisted_detected_on     = d.delisted_detected_on,
                        delisted_on              = d.delisted_on,
                        updated_at               = d.updated_at;

-- 일별 시세. 시세 이력 시작일(공개 기준일 157주 전 그 주의 월요일)부터 마지막 시세일까지 평일마다 한 행. 상장일 전은 넣지 않는다
-- 위험 수준 산출 방식(156주·52~155주·52주 미만)이 이 기간과 맞는다. 휴장일은 따로 빼지 않는다
-- 종가는 1년 수익률만큼 기울어진 추세에 ±1% 안의 흔들림을 더한 값이다
INSERT INTO etf_price_daily (ticker, base_date, close_price, change_price, change_rate, open_price, high_price, low_price,
                             volume, trade_value, market_cap, net_assets, nav, listed_shares, collected_at)
SELECT p.ticker,
       p.base_date,
       p.close_price,
       p.close_price - p.prev_close,
       ROUND((p.close_price - p.prev_close) / p.prev_close * 100, 6),
       IFNULL(p.prev_close, p.close_price),
       ROUND(GREATEST(IFNULL(p.prev_close, p.close_price), p.close_price) * 1.003),
       ROUND(LEAST(IFNULL(p.prev_close, p.close_price), p.close_price) * 0.997),
       ROUND(p.trade_value / p.close_price),
       p.trade_value,
       ROUND(p.net_assets / ROUND(p.close_price * 1.0005, 2)) * p.close_price,
       p.net_assets,
       ROUND(p.close_price * 1.0005, 2),
       ROUND(p.net_assets / ROUND(p.close_price * 1.0005, 2)),
       TIMESTAMP(p.base_date, '09:00:00')
FROM (SELECT q.*, LAG(q.close_price) OVER (PARTITION BY q.ticker ORDER BY q.base_date) AS prev_close
      FROM (SELECT m.ticker,
                   t.base_date,
                   ROUND(m.close_price
                       * GREATEST(0.3, 1 - DATEDIFF(@d0, t.base_date) / 365 * IFNULL(s.return_1y, 0) / 100)
                       * (1 + (MOD(CAST(SUBSTRING(m.ticker, 2) AS SIGNED) * 7
                           + DATEDIFF(@d0, t.base_date) * 3, 11) - 5) * 0.002)) AS close_price,
                   m.trade_value_mil * 1000000
                       * (10 + MOD(CAST(SUBSTRING(m.ticker, 2) AS SIGNED) + DATEDIFF(@d0, t.base_date), 5))
                       DIV 10 AS trade_value,
                   m.net_assets_eok * 100000000 AS net_assets
            FROM dummy_etf_market_seed m
            JOIN dummy_etf_seed s ON s.ticker = m.ticker
            JOIN (SELECT DATE_ADD(@history_start, INTERVAL d.n DAY) AS base_date
                  FROM (SELECT a.n + b.n * 10 + c.n * 100 + e.n * 1000 AS n
                        FROM (VALUES ROW (0), ROW (1), ROW (2), ROW (3), ROW (4), ROW (5), ROW (6), ROW (7), ROW (8),
                                     ROW (9)) AS a (n)
                        CROSS JOIN (VALUES ROW (0), ROW (1), ROW (2), ROW (3), ROW (4), ROW (5), ROW (6), ROW (7),
                                           ROW (8), ROW (9)) AS b (n)
                        CROSS JOIN (VALUES ROW (0), ROW (1), ROW (2), ROW (3), ROW (4), ROW (5), ROW (6), ROW (7),
                                           ROW (8), ROW (9)) AS c (n)
                        CROSS JOIN (VALUES ROW (0), ROW (1)) AS e (n)) AS d
                  WHERE DAYOFWEEK(DATE_ADD(@history_start, INTERVAL d.n DAY)) BETWEEN 2 AND 6) AS t
                 ON t.base_date BETWEEN s.listed_date AND m.last_price_date) AS q) AS p;

-- 공개 기준일. 한 행(id = 1)
INSERT INTO publish_state (id, published_base_date, published_at)
VALUES (1, @d0, TIMESTAMP(@d0, '04:00:00'))
AS d
ON DUPLICATE KEY UPDATE published_base_date = d.published_base_date,
                        published_at        = d.published_at;

-- 종가 스냅샷. 공개 때처럼 종목별 가장 최근 시세 행으로 만들고, 공개 기준일보다 오래되면 종가 미갱신이다
INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, trade_value, net_assets, is_stale)
SELECT d.ticker,
       d.base_date,
       d.close_price,
       IF(d.base_date < p.published_base_date, NULL, d.change_rate),
       IF(d.base_date < p.published_base_date, NULL, d.trade_value),
       d.net_assets,
       d.base_date < p.published_base_date
FROM (SELECT x.*, ROW_NUMBER() OVER (PARTITION BY x.ticker ORDER BY x.base_date DESC) AS recency
      FROM etf_price_daily x
      WHERE x.ticker LIKE 'D%') AS d
JOIN publish_state p ON p.id = 1
WHERE d.recency = 1;

-- 보수. 총보수를 세부 항목으로 나눠 둔다. 총보수가 없으면(미확인) 세부 항목도 비운다
INSERT INTO etf_fee (ticker, total_fee, ter, trading_cost, components, as_of)
SELECT m.ticker,
       m.total_fee,
       m.total_fee + 0.012,
       IF(m.total_fee IS NULL, NULL, 0.01 + MOD(CAST(SUBSTRING(m.ticker, 2) AS SIGNED), 5) * 0.01),
       IF(m.total_fee IS NULL, NULL,
          JSON_OBJECT('운용보수', ROUND(m.total_fee * 0.8, 6),
                      '판매보수', ROUND(m.total_fee * 0.1, 6),
                      '수탁보수', ROUND(m.total_fee * 0.05, 6),
                      '사무관리보수', m.total_fee - ROUND(m.total_fee * 0.8, 6) - ROUND(m.total_fee * 0.1, 6)
                          - ROUND(m.total_fee * 0.05, 6))),
       e.etfro_as_of
FROM dummy_etf_market_seed m
JOIN etf e ON e.ticker = m.ticker;

-- 구성종목명 묶음. 같은 묶음 ETF끼리 구성종목이 겹쳐 추천의 유사도 점수가 높게 나온다(Issue #177)
-- 주식은 테마별로 나누고, 국내 시장대표는 비교 후보(CMP-03) 겹침 경우에 맞춰 일부만 겹치게 나눈다. 채권·단기 자금·원자재·통화는
-- ETF마다 따로 둬 다른 ETF와 겹치지 않는다. 순위 순 11개. 종목명이 같으면 같은 종목이다(아래에서 같은 코드를 준다)
CREATE TEMPORARY TABLE dummy_holding_group_seed (
	holding_group VARCHAR(20) NOT NULL PRIMARY KEY,
	names         JSON        NOT NULL
);

INSERT INTO dummy_holding_group_seed
VALUES ('KR_MARKET', '["더미전자", "더미반도체소재", "더미화학", "더미자동차", "더미금융지주", "더미바이오", "더미소프트웨어", "더미통신", "더미건설", "더미식품", "더미유통"]'),
       ('GLOBAL_MARKET', '["더미글로벌플랫폼", "더미글로벌소비재", "더미글로벌헬스케어", "더미글로벌에너지", "더미글로벌은행", "더미글로벌보험", "더미글로벌통신", "더미글로벌유틸리티", "더미글로벌산업재", "더미글로벌소재", "더미글로벌리테일"]'),
       ('SEMICONDUCTOR', '["더미메모리칩", "더미파운드리", "더미반도체장비", "더미웨이퍼", "더미반도체패키징", "더미설계자산", "더미반도체검사", "더미전력반도체", "더미식각장비", "더미증착장비", "더미반도체가스"]'),
       ('AI_TECH', '["더미클라우드", "더미AI플랫폼", "더미검색포털", "더미데이터센터", "더미보안소프트웨어", "더미로봇", "더미자율주행", "더미전자결제", "더미게임", "더미메신저", "더미협업툴"]'),
       ('BATTERY', '["더미배터리셀", "더미양극재", "더미음극재", "더미전해액", "더미분리막", "더미리튬", "더미니켈제련", "더미배터리장비", "더미동박", "더미전고체소재", "더미배터리재활용"]'),
       ('DIVIDEND', '["더미고배당은행", "더미고배당증권", "더미고배당보험", "더미담배", "더미가스공사", "더미전력공사", "더미정유", "더미통신배당", "더미철강", "더미지주회사", "더미해운"]'),
       ('CONSUMER', '["더미식품제조", "더미대형마트", "더미화장품", "더미의류", "더미주류", "더미면세점", "더미홈쇼핑", "더미여행", "더미가전", "더미제과", "더미음료"]'),
       ('BIO', '["더미제약", "더미의료기기", "더미진단키트", "더미백신", "더미위탁생산", "더미신약개발", "더미병원정보", "더미치과재료", "더미헬스케어", "더미임상대행", "더미바이오시밀러"]'),
       ('REIT', '["더미오피스리츠", "더미물류리츠", "더미리테일리츠", "더미호텔리츠", "더미주거리츠", "더미데이터센터리츠", "더미인프라리츠", "더미해외리츠", "더미주유소리츠", "더미헬스케어리츠", "더미복합리츠"]'),
       ('BOND', '["더미국고채 2029-06", "더미국고채 2031-12", "더미통안채 2027-03", "더미국고채 2028-09", "더미산금채 2027-11", "더미국고채 2033-06", "더미통안채 2027-09", "더미국고채 2030-03", "더미중기채 2028-03", "더미국고채 2034-12", "더미통안채 2027-12"]'),
       ('KR_MIDSMALL', '["더미건설", "더미중견부품", "더미식품", "더미섬유", "더미제지", "더미시멘트", "더미가구", "더미완구", "더미인쇄", "더미농기계", "더미통신"]'),
       ('KR_ACTIVE', '["더미전자", "더미자동차", "더미반도체소재", "더미조선", "더미금융지주", "더미방산", "더미소프트웨어", "더미원전", "더미엔터", "더미항공", "더미전선"]'),
       ('MIXED', '["더미전자", "더미반도체소재", "더미화학", "더미회사채 2028-06", "더미회사채 2029-12", "더미은행채 2027-08", "더미공사채 2030-06", "더미회사채 2031-03", "더미은행채 2028-02", "더미공사채 2032-09", "더미회사채 2033-12"]'),
       ('BOND_SHORT', '["더미통안채 2027-01", "더미통안채 2027-02", "더미국고채 2027-06", "더미통안채 2027-04", "더미산금채 2027-05", "더미통안채 2027-06", "더미국고채 2027-12", "더미통안채 2027-08", "더미산금채 2027-10", "더미통안채 2027-11", "더미국고채 2028-03"]'),
       ('CD', '["더미은행 CD 2027-01", "더미은행 CD 2027-02", "더미은행 CD 2027-03", "더미은행 CD 2027-04", "더미은행 CD 2027-05", "더미은행 CD 2027-06", "더미은행 CD 2027-07", "더미은행 CD 2027-08", "더미은행 CD 2027-09", "더미은행 CD 2027-10", "더미은행 CD 2027-11"]'),
       ('MMF', '["더미 콜론", "더미 RP 매수", "더미 전단채 A", "더미 전단채 B", "더미 기업어음 A", "더미 기업어음 B", "더미 발행어음", "더미 정기예금", "더미 전단채 C", "더미 기업어음 C", "더미 전단채 D"]'),
       ('US_BOND', '["더미미국국채 2034-11", "더미미국국채 2035-02", "더미미국국채 2034-08", "더미미국국채 2035-05", "더미미국국채 2034-05", "더미미국국채 2035-08", "더미미국국채 2034-02", "더미미국국채 2033-11", "더미미국국채 2035-11", "더미미국국채 2033-08", "더미미국국채 2036-02"]'),
       ('GOLD', '["더미 금 현물 보관분 A", "더미 금 현물 보관분 B", "더미 금 현물 보관분 C", "더미 금 현물 보관분 D", "더미 금 현물 보관분 E", "더미 금 현물 보관분 F", "더미 금 현물 보관분 G", "더미 금 현물 보관분 H", "더미 금 현물 보관분 I", "더미 금 현물 보관분 J", "더미 금 현물 보관분 K"]'),
       ('OIL', '["더미 원유 근월물", "더미 원유 차월물", "더미 원유 3월물", "더미 원유 4월물", "더미 원유 5월물", "더미 원유 6월물", "더미 원유 7월물", "더미 원유 8월물", "더미 원유 9월물", "더미 원유 10월물", "더미 원유 12월물"]'),
       ('USD', '["더미 달러 근월물", "더미 달러 차월물", "더미 달러 3월물", "더미 달러 4월물", "더미 달러 5월물", "더미 달러 6월물", "더미 달러 7월물", "더미 달러 8월물", "더미 달러 9월물", "더미 달러 10월물", "더미 달러 12월물"]');

-- 구성종목. 종목 11개와 현금 1행. 전체 보기(10개 초과)가 나오게 12행이다
-- 비중은 현금을 뺀 퍼센트이고, D00030은 비중을 주지 않은 경우(미공개)다
INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, symbol, code, market, weight, evaluation_amount, unit_per_cu,
                         is_cash_or_derivative)
SELECT e.ticker,
       h.holding_rank,
       h.holding_name,
       h.holding_name,
       NULL,
       h.holding_code,
       -- 미국 ETF는 미국 거래소 시장 값을 줘 ETF 소식의 미국 기업(SEC)으로 이어진다(UPD-07 보충 '대상 기업', Issue #349)
       IF(h.is_cash, NULL, CASE WHEN e.region IS NULL OR e.region = 'DOMESTIC' THEN '국내'
                                WHEN e.region = 'US' THEN '해외(뉴욕)'
                                ELSE '해외' END),
       IF(e.ticker = 'D00030', NULL, h.weight),
       IF(e.ticker = 'D00030', NULL, ROUND(m.net_assets_eok * 100000000 * IFNULL(h.weight, 2) / 100 * 0.98, 2)),
       IF(h.is_cash, NULL, 120 - h.holding_rank * 9),
       h.is_cash
FROM etf e
JOIN dummy_etf_market_seed m ON m.ticker = e.ticker
-- 코드는 종목명마다 하나다. 종목명 순서로 'DM'과 숫자 3자리, 끝에 '0'을 매겨 같은 종목명은 어느 묶음에서나 같은 코드다. 현금은 코드가 없다
-- 끝을 '0'으로 두는 것은 ETF 소식이 우선주를 앞 5자리 + '0'인 본주로 잇기 때문이다. 끝이 달라도 앞 5자리가 같으면 한 기업이 된다(Issue #349)
-- 종목명을 더하거나 바꾸면 뒤 순서의 코드가 다시 매겨진다. 그래서 테스트·문서에 코드 값을 적지 않고 종목명으로 가리킨다
JOIN (SELECT g.holding_group, n.holding_rank, n.holding_name, w.weight, n.holding_rank = 12 AS is_cash,
             IF(n.holding_rank = 12, NULL,
                CONCAT('DM', LPAD(DENSE_RANK() OVER (PARTITION BY n.holding_rank = 12
                                                     ORDER BY n.holding_name COLLATE utf8mb4_bin), 3, '0'), '0')) AS holding_code
      FROM dummy_holding_group_seed g
      CROSS JOIN JSON_TABLE(JSON_ARRAY_APPEND(g.names, '$', '원화예금'), '$[*]'
                            COLUMNS (holding_rank FOR ORDINALITY, holding_name VARCHAR(100) PATH '$')) AS n
      JOIN (VALUES ROW (1, 20), ROW (2, 15), ROW (3, 12), ROW (4, 10), ROW (5, 9), ROW (6, 8), ROW (7, 7), ROW (8, 6),
                   ROW (9, 5), ROW (10, 4), ROW (11, 4), ROW (12, NULL)) AS w (holding_rank, weight)
           ON w.holding_rank = n.holding_rank) AS h
     ON h.holding_group = CASE
                              WHEN e.ticker IN ('D00007', 'D00010', 'D00011', 'D00032') THEN 'SEMICONDUCTOR'
                              WHEN e.ticker IN ('D00008', 'D00012') THEN 'AI_TECH'
                              WHEN e.ticker IN ('D00009', 'D00028') THEN 'BATTERY'
                              WHEN e.ticker IN ('D00026', 'D00027') THEN 'DIVIDEND'
                              WHEN e.ticker IN ('D00003', 'D00004', 'D00005', 'D00006', 'D00015') THEN 'GLOBAL_MARKET'
                              WHEN e.ticker = 'D00031' THEN 'CONSUMER'
                              WHEN e.ticker = 'D00033' THEN 'BIO'
                              WHEN e.ticker = 'D00002' THEN 'KR_MIDSMALL'
                              WHEN e.ticker = 'D00030' THEN 'KR_ACTIVE'
                              WHEN e.ticker = 'D00025' THEN 'MIXED'
                              WHEN e.ticker = 'D00016' THEN 'BOND'
                              WHEN e.ticker = 'D00017' THEN 'BOND_SHORT'
                              WHEN e.ticker = 'D00018' THEN 'CD'
                              WHEN e.ticker = 'D00019' THEN 'MMF'
                              WHEN e.ticker = 'D00020' THEN 'US_BOND'
                              WHEN e.ticker = 'D00021' THEN 'GOLD'
                              WHEN e.ticker = 'D00022' THEN 'OIL'
                              WHEN e.ticker = 'D00023' THEN 'REIT'
                              WHEN e.ticker = 'D00024' THEN 'USD'
                              ELSE 'KR_MARKET' END
WHERE e.ticker LIKE 'D%';

-- 상위 10종목 스냅샷. 하루치만 둔다. 수집 코드처럼 ETFro 마지막 성공일에 쓴다(임베딩 입력이 이 날짜의 행을 읽는다, Issue #262)
INSERT INTO etf_holding_top10_snapshot (ticker, base_date, holding_rank, name, code, weight)
SELECT h.ticker, e.etfro_last_success_date, h.holding_rank, h.name, h.code, h.weight
FROM etf_holding h
JOIN etf e ON e.ticker = h.ticker
WHERE h.ticker LIKE 'D%'
  AND h.holding_rank <= 10
  AND NOT h.is_cash_or_derivative;

-- 분배금. 공개 기준일 전달까지 12개월의 월말을 지급기준일로, 분배 주기에 맞는 달에만 넣는다. 상장일 전·상장폐지 뒤 달은 넣지 않는다
-- 월 12회, 분기 4회(1·4·7·10월), 반기 2회(4·10월), 연 1회(4월), 판단 불가는 상장 다음 달 말에 1회, 없음·정보 미확인은 0회
INSERT INTO etf_distribution (ticker, record_date, pay_date, amount_per_share, updated_at)
SELECT e.ticker,
       r.record_date,
       DATE_ADD(r.record_date, INTERVAL 3 DAY),
       ROUND(m.close_price * CASE e.distribution_frequency
                                 WHEN 'MONTHLY' THEN 0.004
                                 WHEN 'QUARTERLY' THEN 0.005
                                 WHEN 'SEMI_ANNUAL' THEN 0.009
                                 ELSE 0.012 END),
       TIMESTAMP(@d0)
FROM etf e
JOIN dummy_etf_market_seed m ON m.ticker = e.ticker
JOIN (SELECT LAST_DAY(DATE_SUB(DATE_SUB(@d0, INTERVAL DAYOFMONTH(@d0) - 1 DAY), INTERVAL n.months_ago + 1 MONTH))
                 AS record_date
      FROM (VALUES ROW (0), ROW (1), ROW (2), ROW (3), ROW (4), ROW (5), ROW (6), ROW (7), ROW (8), ROW (9), ROW (10),
                   ROW (11)) AS n (months_ago)) AS r
     ON r.record_date BETWEEN e.listed_date AND m.last_price_date
WHERE e.ticker LIKE 'D%'
  AND CASE e.distribution_frequency
          WHEN 'MONTHLY' THEN TRUE
          WHEN 'QUARTERLY' THEN MONTH(r.record_date) IN (1, 4, 7, 10)
          WHEN 'SEMI_ANNUAL' THEN MONTH(r.record_date) IN (4, 10)
          WHEN 'ANNUAL' THEN MONTH(r.record_date) = 4
          WHEN 'UNDETERMINED' THEN r.record_date = LAST_DAY(DATE_ADD(e.listed_date, INTERVAL 1 MONTH))
          ELSE FALSE END;

-- 위험 수준. 계산 기준일은 공개 기준일(상장폐지 종목은 마지막 시세일)
-- 주간 수익률 개수는 시세 이력(시세 이력 시작일 또는 상장일부터 계산 기준일까지)의 주 수이고 156개에서 자른다
-- 산출 방식은 개수로 정한다(risk-level.md 1-4). 확인 중이면 개수를 두지 않는다
INSERT INTO etf_risk_level (ticker, risk_level, volatility, calc_base_date, method, weeks_used, missing_reason)
SELECT r.ticker,
       r.risk_level,
       r.volatility,
       r.calc_base_date,
       CASE
           WHEN r.risk_level IS NULL THEN NULL
           WHEN r.weeks_used >= 156 THEN 'STANDARD'
           WHEN r.weeks_used >= 52 THEN 'SHORT_HISTORY'
           ELSE 'ASSET_CLASS' END,
       r.weeks_used,
       r.risk_missing_reason
FROM (SELECT m.ticker,
             m.risk_level,
             m.volatility,
             LEAST(@d0, m.last_price_date) AS calc_base_date,
             IF(m.risk_missing_reason = 'CHECKING', NULL,
                LEAST(156, DATEDIFF(LEAST(@d0, m.last_price_date),
                                    GREATEST(@history_start, s.listed_date)) DIV 7)) AS weeks_used,
             m.risk_missing_reason
      FROM dummy_etf_market_seed m
      JOIN dummy_etf_seed s ON s.ticker = m.ticker) AS r;

-- 시연용 예시 평가 (MVP-D09, Issue #238). ETF별 개수로 두고, 실제 평가와 따로 둬 집계에서 더한다
-- 5명 이상(% 표시): D00001(24명), D00007(12명), D00003(딱 5명). 5명 미만('아직 평가가 적어요'): D00002(3명), D00009(4명)
-- 상장폐지 D00032는 평가가 있어도 화면에 보이지 않는다. 그 밖의 종목은 예시 평가가 없다
INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count)
VALUES ('D00001', 18, 6),
       ('D00007', 9, 3),
       ('D00003', 3, 2),
       ('D00002', 2, 1),
       ('D00009', 1, 3),
       ('D00032', 5, 2);

DROP TEMPORARY TABLE dummy_etf_seed;
DROP TEMPORARY TABLE dummy_etf_market_seed;
DROP TEMPORARY TABLE dummy_holding_group_seed;
