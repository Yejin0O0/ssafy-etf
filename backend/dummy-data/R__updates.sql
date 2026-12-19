-- 더미 ETF 소식 (ADR 0031, UPD-01~07, Issue #349). dummy 프로필에서만 적용된다
-- 기업·공시·해설은 모두 가짜다. 기업은 R__etf.sql의 더미 구성종목 이름으로 고르고, 실제 KRX·ETFro 값과 실제 공시를 쓰지 않는다
-- R__etf.sql 뒤에 적용된다(파일 이름 순). 구성종목 코드는 그 파일이 매기므로 여기서는 종목명으로 찾는다
--
-- repeatable 마이그레이션이라 파일이 바뀌거나 placeholder(trading_day_0~5)가 바뀌면 다시 적용된다.
-- 다시 적용돼도 겹치지 않게 source_key가 'DUMMY'로 시작하는 소식을 지우고 다시 넣는다. 기업 연결표는 (시장, 키)로 덮어쓴다
--
-- 날짜는 고정하지 않는다. 화면에 보일 소식은 @d0~@d2로 둬 서버를 켠 날의 최근 7일 안에 들게 한다(R__etf.sql과 같은 placeholder).
-- @d3은 월요일 아침처럼 기대 기준일이 오늘보다 며칠 앞이면 7일 밖이 될 수 있어 해설 대기 소식에만 쓴다.
-- 그래서 D00032 상장폐지 소식의 발표일(@d2)은 R__etf.sql의 감지일(@d3)과 한 거래일 다르다
--
-- 화면 경우
-- - 상단 카드: 기준금리가 있어 비회원·관심 ETF 없는 회원은 기준금리다. 관심 ETF로 D00001을 담으면 그 보수 변경, D00032를 담으면 그 상장폐지다
-- - 기업 공시: 더미전자(담은 ETF 여러 개), 더미반도체소재(정정본만 목록), 더미식품(해설 실패·기본 문구),
--   더미유통(담은 ETF 수 0, 상세만), 더미글로벌플랫폼(SEC 실적 발표와 8-K/A 정정)
-- - ETF 자체 변화: 보수 변경 D00001, 기초지수 변경 D00007, 이름 변경 D00008, 분배금 D00027, 같은 날 신규 상장 3개(주 묶음 한 줄),
--   상장폐지 D00032(7일 안), D00033(7일 밖)
-- - 보이지 않는 소식: 숨김(HIDDEN), 해설 대기(COLLECTED), 지난 수집(SKIPPED). 상세는 찾을 수 없음이다
-- - 보관 기간이 지난 소식: 120일 전 더미전자 공시(상세만)
-- - 내 관심 ETF 소식: 더미 DB에서 가입한 회원이 관심 ETF로 D00001(기업 공시가 붙는다), D00021(ETF 변경 소식만 보여요),
--   D00032(상장폐지 소식만), D00016(최근 7일 변화 없음)을 담으면 본다

SET @d0 = DATE '${trading_day_0}';
SET @d1 = DATE '${trading_day_1}';
SET @d2 = DATE '${trading_day_2}';
SET @d3 = DATE '${trading_day_3}';
SET @now = UTC_TIMESTAMP(6);

-- 지난 더미 소식을 지운다. 정정 잇기(자기 참조 FK)를 먼저 끊는다
UPDATE update_item SET corrects_item_id = NULL WHERE source_key LIKE 'DUMMY%';
DELETE x FROM update_explanation x JOIN update_item i ON i.id = x.update_item_id WHERE i.source_key LIKE 'DUMMY%';
DELETE t FROM update_source_text t JOIN update_item i ON i.id = t.update_item_id WHERE i.source_key LIKE 'DUMMY%';
DELETE FROM update_item WHERE source_key LIKE 'DUMMY%';

-- 기업 연결표. 키는 더미 구성종목 코드다(국내는 본주 코드, 미국은 티커). 고유번호·CIK는 가짜다
INSERT INTO update_company (market, company_key, corp_code, cik, name, is_target, needs_backfill, synced_at)
SELECT c.market, h.code, c.corp_code, c.cik, c.name, TRUE, FALSE, @now
FROM (VALUES ROW ('KR', '더미전자', '99000001', NULL),
             ROW ('KR', '더미반도체소재', '99000002', NULL),
             ROW ('KR', '더미식품', '99000003', NULL),
             ROW ('KR', '더미유통', '99000004', NULL),
             ROW ('KR', '더미메모리칩', '99000005', NULL),
             ROW ('KR', '더미통신', '99000006', NULL),
             ROW ('US', '더미글로벌플랫폼', NULL, '9900001')) AS c (market, name, corp_code, cik)
JOIN (SELECT name, MIN(code) AS code FROM etf_holding WHERE ticker LIKE 'D%' AND code IS NOT NULL GROUP BY name) AS h
     ON h.name = c.name
ON DUPLICATE KEY UPDATE corp_code = VALUES(corp_code), cik = VALUES(cik), name = VALUES(name),
                        is_target = VALUES(is_target), synced_at = VALUES(synced_at);

-- 담은 ETF 수가 0이라 대상이 아닌 기업(UPD-07 보충 '대상 기업')
UPDATE update_company SET is_target = FALSE WHERE name = '더미유통' AND corp_code = '99000004';

DROP TEMPORARY TABLE IF EXISTS dummy_update_seed;

CREATE TEMPORARY TABLE dummy_update_seed (
	source_key    VARCHAR(100) NOT NULL PRIMARY KEY,
	source        VARCHAR(10)  NOT NULL,
	update_type   VARCHAR(20)  NOT NULL,
	title         VARCHAR(300) NOT NULL,
	published     DATE         NOT NULL,
	published_at  DATETIME(6)  NULL,
	source_url    VARCHAR(500) NOT NULL,
	target_kind   VARCHAR(10)  NOT NULL,
	company_name  VARCHAR(200) NULL,
	etf_ticker    VARCHAR(6)   NULL,
	corrects_key  VARCHAR(100) NULL,
	is_correction BOOLEAN      NOT NULL,
	status        VARCHAR(10)  NOT NULL,
	generator     VARCHAR(10)  NULL,
	summary       VARCHAR(300) NULL
);

-- 기업 공시 제목은 원래 값이다(DART 보고서명, SEC '<form> <items>'). 화면 제목은 API가 만든다
INSERT INTO dummy_update_seed
VALUES ('DUMMY-DART-0001', 'DART', 'EARNINGS', '연결재무제표기준영업(잠정)실적(공정공시)', @d0, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0001', 'COMPANY', '더미전자', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미전자가 가짜 분기 매출 100원을 공시했어요.'),
       ('DUMMY-DART-0002', 'DART', 'RIGHTS_OFFERING', '주요사항보고서(유상증자결정)', @d1, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0002', 'COMPANY', '더미반도체소재', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미반도체소재가 가짜 신주 10주를 발행하기로 했어요.'),
       ('DUMMY-DART-0003', 'DART', 'RIGHTS_OFFERING', '[기재정정]주요사항보고서(유상증자결정)', @d0, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0003', 'COMPANY', '더미반도체소재', NULL, 'DUMMY-DART-0002',
        TRUE, 'EXPLAINED', 'LLM', '더미반도체소재가 가짜 신주 수를 12주로 고쳤어요.'),
       ('DUMMY-DART-0004', 'DART', 'MERGER_SPLIT', '주요사항보고서(회사합병결정)', @d2, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0004', 'COMPANY', '더미식품', NULL, NULL, FALSE,
        'FALLBACK', NULL, NULL),
       ('DUMMY-DART-0005', 'DART', 'TRADING_HALT', '주권매매거래정지', @d1, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0005', 'COMPANY', '더미유통', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미유통의 가짜 매매거래가 멈췄어요.'),
       ('DUMMY-DART-0006', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', @d2, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0006', 'COMPANY', '더미메모리칩', NULL, NULL, FALSE,
        'HIDDEN', 'LLM', '숨긴 가짜 소식이에요.'),
       ('DUMMY-DART-0007', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', @d3, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0007', 'COMPANY', '더미통신', NULL, NULL, FALSE,
        'COLLECTED', NULL, NULL),
       ('DUMMY-DART-0008', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', DATE_SUB(@d0, INTERVAL 120 DAY), NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0008', 'COMPANY', '더미전자', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '보관 기간이 지난 가짜 소식이에요.'),
       ('DUMMY-DART-0009', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', DATE_SUB(@d0, INTERVAL 20 DAY), NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0009', 'COMPANY', '더미통신', NULL, NULL, FALSE,
        'SKIPPED', NULL, NULL),
       ('DUMMY-SEC-0001', 'SEC', 'SEC_EARNINGS', '8-K 2.02, 9.01', @d1, TIMESTAMP(@d1, '00:30:00'),
        'https://www.sec.gov/Archives/edgar/data/9900001/DUMMY0001/DUMMY-SEC-0001-index.htm', 'COMPANY',
        '더미글로벌플랫폼', NULL, NULL, FALSE, 'EXPLAINED', 'LLM', '더미글로벌플랫폼이 가짜 분기 매출 $100을 발표했어요.'),
       ('DUMMY-SEC-0002', 'SEC', 'SEC_ACQUISITION', '8-K/A 2.01, 9.01', @d0, TIMESTAMP(@d0, '00:10:00'),
        'https://www.sec.gov/Archives/edgar/data/9900001/DUMMY0002/DUMMY-SEC-0002-index.htm', 'COMPANY',
        '더미글로벌플랫폼', NULL, NULL, TRUE, 'EXPLAINED', 'LLM', '더미글로벌플랫폼이 가짜 회사 인수를 마쳤다고 고쳐 냈어요.'),
       ('DUMMY-ETF-0001', 'ETF', 'FEE_CHANGE', '더미 국내대표200 보수 변경', @d1, NULL, '/etfs/D00001', 'ETF', NULL,
        'D00001', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내대표200의 총보수가 연 0.15%에서 연 0.10%로 바뀌었어요.'),
       ('DUMMY-ETF-0002', 'ETF', 'INDEX_CHANGE', '더미 반도체 기초지수 변경', @d2, NULL, '/etfs/D00007', 'ETF', NULL,
        'D00007', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 반도체가 따라가는 지수가 ''더미 옛 지수''에서 ''더미 반도체 지수''로 바뀌었어요.'),
       ('DUMMY-ETF-0003', 'ETF', 'NAME_CHANGE', '더미 인공지능 이름 변경', @d0, NULL, '/etfs/D00008', 'ETF', NULL,
        'D00008', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '''더미 옛 이름''의 이름이 ''더미 인공지능''으로 바뀌었어요.'),
       ('DUMMY-ETF-0004', 'ETF', 'DISTRIBUTION', '더미 국내고배당TR 분배금 100원', @d1, NULL, '/etfs/D00027', 'ETF',
        NULL, 'D00027', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내고배당TR이 1주당 분배금 100원을 정했어요.'),
       ('DUMMY-ETF-0005', 'ETF', 'LISTING', '더미 전고체배터리 신규 상장', @d0, NULL, '/etfs/D00028', 'ETF', NULL,
        'D00028', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 전고체배터리가 새로 상장했어요.'),
       ('DUMMY-ETF-0006', 'ETF', 'LISTING', '더미 분류미확인 신규 상장', @d0, NULL, '/etfs/D00029', 'ETF', NULL,
        'D00029', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 분류미확인이 새로 상장했어요.'),
       ('DUMMY-ETF-0007', 'ETF', 'LISTING', '더미 AI반도체 신규 상장', @d0, NULL, '/etfs/D00010', 'ETF', NULL,
        'D00010', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 AI반도체가 새로 상장했어요.'),
       ('DUMMY-ETF-0008', 'ETF', 'DELISTING', '더미 메모리 상장폐지', @d2, NULL, '/etfs/D00032', 'ETF', NULL,
        'D00032', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 메모리가 상장폐지됐어요.'),
       ('DUMMY-ETF-0009', 'ETF', 'DELISTING', '더미 국내바이오 상장폐지', DATE_SUB(@d0, INTERVAL 30 DAY), NULL,
        '/etfs/D00033', 'ETF', NULL, 'D00033', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내바이오가 상장폐지됐어요.'),
       ('DUMMY-BOK-0001', 'BOK', 'BASE_RATE', '한국은행 기준금리 동결 (연 9.99%)', @d2, NULL,
        'https://www.bok.or.kr/', 'MARKET', NULL, NULL, NULL, FALSE, 'EXPLAINED', 'TEMPLATE',
        '한국은행이 기준금리를 연 9.99%로 그대로 두었어요(더미 값).');

INSERT INTO update_item (source, source_key, update_type, title, published_date, published_at, source_url,
                         target_kind, company_id, etf_ticker, corrects_item_id, is_correction, payload, status,
                         attempt_count, last_error, created_at, updated_at)
SELECT s.source, s.source_key, s.update_type, s.title, s.published, s.published_at, s.source_url, s.target_kind,
       c.id, s.etf_ticker, NULL, s.is_correction, NULL, s.status, IF(s.status = 'FALLBACK', 3, 0),
       IF(s.status = 'FALLBACK', 'DUMMY_CHECK_FAILED', NULL), @now, @now
FROM dummy_update_seed s
LEFT JOIN update_company c ON c.name = s.company_name
                          AND c.market = IF(s.source = 'SEC', 'US', 'KR')
                          AND (c.corp_code LIKE '99%' OR c.cik LIKE '99%')
-- 더미 ETF가 없으면(다른 R__ 파일을 지운 경우) 그 ETF 소식은 넣지 않는다
WHERE s.target_kind <> 'ETF' OR EXISTS (SELECT 1 FROM etf e WHERE e.ticker = s.etf_ticker);

-- 정정 잇기
UPDATE update_item i
JOIN dummy_update_seed s ON s.source_key = i.source_key
JOIN update_item o ON o.source_key = s.corrects_key
SET i.corrects_item_id = o.id;

-- 해설. ETF 자체 변화와 기준금리는 템플릿, 기업 공시는 LLM이다. 근거문장은 원문 발췌에 있는 문장이다
INSERT INTO update_explanation (update_item_id, content, generator, model, prompt_version, check_result, created_at)
SELECT i.id,
       JSON_OBJECT('summary', s.summary,
                   'items', JSON_ARRAY(JSON_OBJECT('sentence', CONCAT(s.summary, ' (더미 항목)'),
                                                   'evidence', CONCAT('더미 근거문장: ', s.title, '.'))),
                   'terms', IF(s.generator = 'LLM',
                               JSON_ARRAY(JSON_OBJECT('term', '더미 용어', 'description', '더미 데이터에 쓰는 가짜 용어 풀이예요.')),
                               JSON_ARRAY())),
       s.generator, IF(s.generator = 'LLM', 'dummy-model', NULL), IF(s.generator = 'LLM', 'v1', NULL),
       IF(s.generator = 'LLM', JSON_OBJECT('passed', JSON_ARRAY('SCHEMA'), 'droppedItems', 0), NULL), @now
FROM update_item i
JOIN dummy_update_seed s ON s.source_key = i.source_key
WHERE s.summary IS NOT NULL;

-- 원문 발췌. 화면에는 근거문장만 보이고 이 문장은 보이지 않는다
INSERT INTO update_source_text (update_item_id, text, text_hash, created_at)
SELECT i.id, CONCAT('더미 근거문장: ', s.title, '. 이 문장은 원문 발췌에만 있는 더미 문장이다.'),
       SHA2(CONCAT('더미 근거문장: ', s.title, '. 이 문장은 원문 발췌에만 있는 더미 문장이다.'), 256), @now
FROM update_item i
JOIN dummy_update_seed s ON s.source_key = i.source_key
WHERE s.source IN ('DART', 'SEC') AND s.status IN ('EXPLAINED', 'COLLECTED', 'HIDDEN');

-- 출처별 마지막 성공 수집(UTC). 기준 시각은 가장 오래된 SEC 시각이다
INSERT INTO update_source_state (source, last_success_at, last_success_date)
VALUES ('DART', TIMESTAMP(@d0, '09:00:00'), @d0),
       ('SEC', TIMESTAMP(@d0, '01:00:00'), @d0),
       ('BOK', TIMESTAMP(@d0, '08:00:00'), @d0),
       ('ETF', TIMESTAMP(@d0, '10:00:00'), @d0)
ON DUPLICATE KEY UPDATE last_success_at = VALUES(last_success_at), last_success_date = VALUES(last_success_date);

-- 금통위 결정회의 일정(가짜). 이미 있는 날짜는 건드리지 않는다
INSERT INTO bok_rate_meeting (meeting_date, statement_url)
VALUES (@d2, NULL)
ON DUPLICATE KEY UPDATE meeting_date = meeting_date;

DROP TEMPORARY TABLE dummy_update_seed;
