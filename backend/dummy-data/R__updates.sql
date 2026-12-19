-- 더미 ETF 소식 (ADR 0031, UPD-01~07, Issue #349). dummy 프로필에서만 적용된다
-- 기업·공시·해설은 모두 가짜다. 기업은 R__etf.sql의 더미 구성종목 이름으로 고르고, 실제 KRX·ETFro 값과 실제 공시를 쓰지 않는다
-- R__etf.sql 뒤에 적용된다(파일 이름 순). 구성종목 코드는 그 파일이 매기므로 여기서는 지금 구성종목의 종목명으로 코드를 찾는다
--
-- repeatable 마이그레이션이라 파일이 바뀌거나 placeholder(korea_today)가 바뀌면 다시 적용된다.
-- 소식은 다른 테이블(해설, 원문 발췌, 정정 잇기)이 가리키므로 지우지 않고 (출처, 소식 키)로 덮어쓴다. 다시 적용해도 소식 ID가 그대로다.
-- 기업 연결표는 (시장, 키)로 덮어쓰고, 구성종목 코드가 바뀌어 어느 소식도 가리키지 않게 된 더미 기업은 지운다
--
-- 날짜는 고정하지 않는다. 최근 7일은 달력 날짜로 세므로 서버를 켠 한국 날짜(korea_today)에서 거꾸로 센다(@t0~@t3).
-- 휴장일이 끼어도 화면에 보일 소식이 7일 밖으로 밀리지 않는다. 그래서 D00032 상장폐지 소식의 발표일은 R__etf.sql의 감지일(거래일)과 다를 수 있다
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

SET @t0 = DATE '${korea_today}';
SET @t1 = DATE_SUB(@t0, INTERVAL 1 DAY);
SET @t2 = DATE_SUB(@t0, INTERVAL 2 DAY);
SET @t3 = DATE_SUB(@t0, INTERVAL 3 DAY);
SET @now = UTC_TIMESTAMP(6);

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
VALUES ('DUMMY-DART-0001', 'DART', 'EARNINGS', '연결재무제표기준영업(잠정)실적(공정공시)', @t0, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0001', 'COMPANY', '더미전자', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미전자가 가짜 분기 매출 100원을 공시했어요.'),
       ('DUMMY-DART-0002', 'DART', 'RIGHTS_OFFERING', '주요사항보고서(유상증자결정)', @t1, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0002', 'COMPANY', '더미반도체소재', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미반도체소재가 가짜 신주 10주를 발행하기로 했어요.'),
       ('DUMMY-DART-0003', 'DART', 'RIGHTS_OFFERING', '[기재정정]주요사항보고서(유상증자결정)', @t0, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0003', 'COMPANY', '더미반도체소재', NULL, 'DUMMY-DART-0002',
        TRUE, 'EXPLAINED', 'LLM', '더미반도체소재가 가짜 신주 수를 12주로 고쳤어요.'),
       ('DUMMY-DART-0004', 'DART', 'MERGER_SPLIT', '주요사항보고서(회사합병결정)', @t2, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0004', 'COMPANY', '더미식품', NULL, NULL, FALSE,
        'FALLBACK', NULL, NULL),
       ('DUMMY-DART-0005', 'DART', 'TRADING_HALT', '주권매매거래정지', @t1, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0005', 'COMPANY', '더미유통', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '더미유통의 가짜 매매거래가 멈췄어요.'),
       ('DUMMY-DART-0006', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', @t2, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0006', 'COMPANY', '더미메모리칩', NULL, NULL, FALSE,
        'HIDDEN', 'LLM', '숨긴 가짜 소식이에요.'),
       ('DUMMY-DART-0007', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', @t3, NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0007', 'COMPANY', '더미통신', NULL, NULL, FALSE,
        'COLLECTED', NULL, NULL),
       ('DUMMY-DART-0008', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', DATE_SUB(@t0, INTERVAL 120 DAY), NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0008', 'COMPANY', '더미전자', NULL, NULL, FALSE,
        'EXPLAINED', 'LLM', '보관 기간이 지난 가짜 소식이에요.'),
       ('DUMMY-DART-0009', 'DART', 'EARNINGS', '영업(잠정)실적(공정공시)', DATE_SUB(@t0, INTERVAL 20 DAY), NULL,
        'https://dart.fss.or.kr/dsaf001/main.do?rcpNo=DUMMY0009', 'COMPANY', '더미통신', NULL, NULL, FALSE,
        'SKIPPED', NULL, NULL),
       ('DUMMY-SEC-0001', 'SEC', 'SEC_EARNINGS', '8-K 2.02, 9.01', @t2, TIMESTAMP(@t2, '00:30:00'),
        'https://www.sec.gov/Archives/edgar/data/9900001/DUMMY0001/DUMMY-SEC-0001-index.htm', 'COMPANY',
        '더미글로벌플랫폼', NULL, NULL, FALSE, 'EXPLAINED', 'LLM', '더미글로벌플랫폼이 가짜 분기 매출 $100을 발표했어요.'),
       ('DUMMY-SEC-0002', 'SEC', 'SEC_ACQUISITION', '8-K/A 2.01, 9.01', @t1, TIMESTAMP(@t1, '00:10:00'),
        'https://www.sec.gov/Archives/edgar/data/9900001/DUMMY0002/DUMMY-SEC-0002-index.htm', 'COMPANY',
        '더미글로벌플랫폼', NULL, NULL, TRUE, 'EXPLAINED', 'LLM', '더미글로벌플랫폼이 가짜 회사 인수를 마쳤다고 고쳐 냈어요.'),
       ('DUMMY-ETF-0001', 'ETF', 'FEE_CHANGE', '더미 국내대표200 보수 변경', @t1, NULL, '/etfs/D00001', 'ETF', NULL,
        'D00001', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내대표200의 총보수가 연 0.15%에서 연 0.10%로 바뀌었어요.'),
       ('DUMMY-ETF-0002', 'ETF', 'INDEX_CHANGE', '더미 반도체 기초지수 변경', @t2, NULL, '/etfs/D00007', 'ETF', NULL,
        'D00007', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 반도체가 따라가는 지수가 ''더미 옛 지수''에서 ''더미 반도체 지수''로 바뀌었어요.'),
       ('DUMMY-ETF-0003', 'ETF', 'NAME_CHANGE', '더미 인공지능 이름 변경', @t0, NULL, '/etfs/D00008', 'ETF', NULL,
        'D00008', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '''더미 옛 이름''의 이름이 ''더미 인공지능''으로 바뀌었어요.'),
       ('DUMMY-ETF-0004', 'ETF', 'DISTRIBUTION', '더미 국내고배당TR 분배금 100원', @t1, NULL, '/etfs/D00027', 'ETF',
        NULL, 'D00027', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내고배당TR이 1주당 분배금 100원을 정했어요.'),
       ('DUMMY-ETF-0005', 'ETF', 'LISTING', '더미 전고체배터리 신규 상장', @t0, NULL, '/etfs/D00028', 'ETF', NULL,
        'D00028', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 전고체배터리가 새로 상장했어요.'),
       ('DUMMY-ETF-0006', 'ETF', 'LISTING', '더미 분류미확인 신규 상장', @t0, NULL, '/etfs/D00029', 'ETF', NULL,
        'D00029', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 분류미확인이 새로 상장했어요.'),
       ('DUMMY-ETF-0007', 'ETF', 'LISTING', '더미 AI반도체 신규 상장', @t0, NULL, '/etfs/D00010', 'ETF', NULL,
        'D00010', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 AI반도체가 새로 상장했어요.'),
       ('DUMMY-ETF-0008', 'ETF', 'DELISTING', '더미 메모리 상장폐지', @t2, NULL, '/etfs/D00032', 'ETF', NULL,
        'D00032', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 메모리가 상장폐지됐어요.'),
       ('DUMMY-ETF-0009', 'ETF', 'DELISTING', '더미 국내바이오 상장폐지', DATE_SUB(@t0, INTERVAL 30 DAY), NULL,
        '/etfs/D00033', 'ETF', NULL, 'D00033', NULL, FALSE, 'EXPLAINED', 'TEMPLATE', '더미 국내바이오가 상장폐지됐어요.'),
       ('DUMMY-BOK-0001', 'BOK', 'BASE_RATE', '한국은행 기준금리 동결 (연 9.99%)', @t2, NULL,
        'https://www.bok.or.kr/', 'MARKET', NULL, NULL, NULL, FALSE, 'EXPLAINED', 'TEMPLATE',
        '한국은행이 기준금리를 연 9.99%로 그대로 두었어요(더미 값).');

-- 기업은 지금 구성종목의 코드로 잇는다(코드가 바뀌면 예전 기업 행이 아니라 새 행에 잇는다)
INSERT INTO update_item (source, source_key, update_type, title, published_date, published_at, source_url,
                         target_kind, company_id, etf_ticker, corrects_item_id, is_correction, payload, status,
                         attempt_count, last_error, created_at, updated_at)
SELECT s.source, s.source_key, s.update_type, s.title, s.published, s.published_at, s.source_url, s.target_kind,
       c.id, s.etf_ticker, NULL, s.is_correction, NULL, s.status, IF(s.status = 'FALLBACK', 3, 0),
       IF(s.status = 'FALLBACK', 'DUMMY_CHECK_FAILED', NULL), @now, @now
FROM dummy_update_seed s
LEFT JOIN (SELECT name, MIN(code) AS code FROM etf_holding WHERE ticker LIKE 'D%' AND code IS NOT NULL GROUP BY name) AS h
       ON h.name = s.company_name
LEFT JOIN update_company c ON c.market = IF(s.source = 'SEC', 'US', 'KR') AND c.company_key = h.code
-- 더미 ETF·구성종목이 없으면(다른 R__ 파일을 지운 경우) 그 소식은 넣지 않는다
WHERE (s.target_kind <> 'ETF' OR EXISTS (SELECT 1 FROM etf e WHERE e.ticker = s.etf_ticker))
  AND (s.target_kind <> 'COMPANY' OR c.id IS NOT NULL)
ON DUPLICATE KEY UPDATE update_type = VALUES(update_type), title = VALUES(title),
                        published_date = VALUES(published_date), published_at = VALUES(published_at),
                        source_url = VALUES(source_url), target_kind = VALUES(target_kind),
                        company_id = VALUES(company_id), etf_ticker = VALUES(etf_ticker), corrects_item_id = NULL,
                        is_correction = VALUES(is_correction), status = VALUES(status),
                        attempt_count = VALUES(attempt_count), last_error = VALUES(last_error),
                        updated_at = VALUES(updated_at);

-- 구성종목 코드가 바뀌어 어느 소식도 가리키지 않는 더미 기업(가짜 고유번호·CIK)
DELETE FROM update_company
WHERE (corp_code LIKE '99%' OR cik LIKE '99%')
  AND id NOT IN (SELECT company_id FROM (SELECT DISTINCT company_id FROM update_item
                                         WHERE company_id IS NOT NULL) AS used);

-- 정정 잇기
UPDATE update_item i
JOIN dummy_update_seed s ON s.source_key = i.source_key
JOIN update_item o ON o.source_key = s.corrects_key
SET i.corrects_item_id = o.id;

-- 해설. ETF 자체 변화와 기준금리는 템플릿, 기업 공시는 LLM이다. 근거문장은 원문 발췌에 있는 문장이다.
-- 해설이 없어야 하는 더미 소식(기본 문구·해설 대기)의 해설은 다른 테이블이 가리키지 않으므로 지운다
DELETE x FROM update_explanation x
JOIN update_item i ON i.id = x.update_item_id
JOIN dummy_update_seed s ON s.source_key = i.source_key
WHERE s.summary IS NULL;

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
WHERE s.summary IS NOT NULL
ON DUPLICATE KEY UPDATE content = VALUES(content), generator = VALUES(generator), model = VALUES(model),
                        prompt_version = VALUES(prompt_version), check_result = VALUES(check_result),
                        created_at = VALUES(created_at);

-- 원문 발췌. 화면에는 근거문장만 보이고 이 문장은 보이지 않는다
INSERT INTO update_source_text (update_item_id, text, text_hash, created_at)
SELECT i.id, CONCAT('더미 근거문장: ', s.title, '. 이 문장은 원문 발췌에만 있는 더미 문장이다.'),
       SHA2(CONCAT('더미 근거문장: ', s.title, '. 이 문장은 원문 발췌에만 있는 더미 문장이다.'), 256), @now
FROM update_item i
JOIN dummy_update_seed s ON s.source_key = i.source_key
WHERE s.source IN ('DART', 'SEC') AND s.status IN ('EXPLAINED', 'COLLECTED', 'HIDDEN')
ON DUPLICATE KEY UPDATE text = VALUES(text), text_hash = VALUES(text_hash);

-- 출처별 마지막 성공 수집(UTC). 서버를 켠 때보다 늦지 않게 전날로 둔다. 기준 시각은 가장 오래된 SEC 시각이다
INSERT INTO update_source_state (source, last_success_at, last_success_date)
VALUES ('DART', TIMESTAMP(@t1, '09:00:00'), @t1),
       ('SEC', TIMESTAMP(@t1, '01:00:00'), @t1),
       ('BOK', TIMESTAMP(@t1, '08:00:00'), @t1),
       ('ETF', TIMESTAMP(@t1, '10:00:00'), @t1)
ON DUPLICATE KEY UPDATE last_success_at = VALUES(last_success_at), last_success_date = VALUES(last_success_date);

-- 금통위 결정회의 일정(가짜). 이미 있는 날짜는 건드리지 않는다
INSERT INTO bok_rate_meeting (meeting_date, statement_url)
VALUES (@t2, NULL)
ON DUPLICATE KEY UPDATE meeting_date = meeting_date;

DROP TEMPORARY TABLE dummy_update_seed;
