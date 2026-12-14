---
요구사항 ID: "MVP-L09"
대분류: "추천"
중분류: "개인화"
소분류: "임베딩"
기능: "임베딩 입력을 상위 10종목 스냅샷으로 만들고 상장폐지 ETF도 생성"
기능 설명: "임베딩 입력의 구성종목명을 MVP-L09대로 상위 10종목(holdings.top[])에서 읽는다. 상장 중에 임베딩을 만들지 못하고 상장폐지된 ETF도 마지막 스냅샷에 쓸 이름이 있으면 임베딩을 만들고, 없으면 '생성 불가'로 기록하고 다시 시도하지 않는다."
제한사항: "구성종목명은 etf_holding_top10_snapshot에서 읽는다. 상장 ETF는 공개된 ETFro 마지막 성공일(etf.etfro_last_success_date)의 행, 상장폐지 ETF는 공개 기준일 이하 가장 최근 base_date의 행이다. 상장폐지 ETF는 이전 임베딩이 없는 종목만 대상이다. 외부 API(KRX·ETFro)를 다시 부르지 않는다. 실패 기록은 batch_failed_item(job_name EMBEDDING)에 남긴다. 실제 API로 받은 KRX·ETFro 수치와 응답 내용은 코드·테스트·커밋·Issue·PR·리뷰에 표시하지 않는다. 테스트는 가짜 값으로 만든다(CONTRIBUTING '스크린샷과 데이터')."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 임베딩 입력을 상위 10종목 스냅샷으로 만들고 상장폐지 ETF도 생성

## 무엇을 만드는가

[배치 설계](../../../docs/design/data-pipeline.md) '임베딩 누락·모델 변경'의 상장폐지 규칙과 '수집 이력'의 `batch_failed_item` 규칙을 `EtfEmbeddingService`에 구현한다. 입력 출처를 MVP-L09와 [필드 매핑](../../../docs/data/field-mapping.md) '임베딩' 행에 맞춘다. 문서 규칙은 #251(PR #252)에서 고쳤다.

### 지금 코드의 문제

- `EtfEmbeddingMapper.xml`의 `findSources`가 `listing_status = 'LISTED'`만 읽는다. 상장 중에 임베딩을 만들지 못한 채(입력 누락, API 실패) 상장폐지된 ETF는 다시 만들어지지 않는다.
- `findSources`가 구성종목명을 전체 구성종목(`etf_holding`, `COALESCE(name_ko, name)`)에서 읽는다. MVP-L09는 `holdings.top[]`의 `name`이다. 출처가 다르다.
- `generateAll`은 입력 누락·API 실패를 로그와 결과 객체(`EtfEmbeddingBatchResult`)로만 돌려준다. `batch_failed_item`에 쓰지 않아 '생성 불가'가 어디에도 남지 않는다.

### 입력

- 기초지수명: `etf.index_name_krx`, 비어 있으면 `etf.index_name_etfro`. 지금과 같다.
- 구성종목명: `etf_holding_top10_snapshot`에서 아래 날짜의 행을 `holding_rank` 순으로 읽는다.
  - 상장 ETF: `base_date`가 공개 테이블 `etf.etfro_last_success_date`(공개된 ETFro 마지막 성공일)인 행만 읽는다. 수집 코드(`EtfroProductStore`)는 `top[]`이 비면 그날 스냅샷 행을 쓰지 않는다. 그날 행이 없으면 이전 날짜로 내려가지 않고 입력 누락으로 본다. 최신 수집이 '상위 구성종목 없음'이라고 했는데 지난 이름으로 임베딩을 만들지 않기 위해서다(MVP-L09 '구성종목명이 하나도 없으면 입력 누락'). 공개 테이블의 값이라 공개 기준일보다 뒤의 스냅샷은 읽히지 않는다.
  - 상장폐지 ETF: `base_date`가 공개 기준일(`publish_state.published_base_date`) 이하인 가장 최근 날짜의 행을 읽는다. 마지막 ETFro 성공일에 `top[]`이 비었으면 그보다 이전 기준일의 행도 쓴다. 배치 설계의 '상장 중에 마지막으로 쌓은 상위 10종목 스냅샷'이 이 행이다. 상장폐지 종목은 ETFro를 다시 부르지 않아 스냅샷이 더 쌓이지 않고, 스냅샷은 지우지 않는다. 지난 이름이라도 그 ETF가 상장 중에 실제로 담았던 종목이고, 쓰지 않으면 '생성 불가'로 영영 남는다.
- 현금·파생 행은 뺀다. 스냅샷에는 `is_cash_or_derivative` 칼럼이 없고 순위가 있는 행만 들어가므로, `code`가 비었거나 이름에 '현금'·'설정현금액'이 든 행을 뺀다(필드 매핑 '전체 구성종목' 행, #251 반영본). 이름의 '선물'로는 빼지 않는다.
- 입력 텍스트는 지금 규칙(`EtfEmbeddingText`)으로 만든다. 외부 API를 다시 부르지 않는다.

### 대상

- 상장 ETF: 지금과 같다(없으면 만들고, 해시나 모델이 바뀌면 다시 만들고, 같으면 재사용).
- 상장폐지 ETF: `etf_embedding` 행이 없는 종목만 대상이다. 이전 임베딩이 있으면 해시를 비교하지 않고 그대로 둔다(마지막 임베딩 보존, MVP-L09). 모델 교체 때의 재생성은 다루지 않는다(배치 설계 '임베딩 누락·모델 변경').

### 결과별 처리

| 경우 | 처리 | `batch_failed_item` |
|---|---|---|
| 상장폐지, 임베딩 없음, 입력 텍스트를 만들 수 있음 | 임베딩을 만들어 저장한다 | 이 종목의 `EMBEDDING` 행을 지운다 |
| 상장폐지, 임베딩 없음, 스냅샷에 쓸 이름이 없음(스냅샷이 없는 경우 포함) | '생성 불가'. 만들지 않는다 | `error_type` `VALIDATION`(④), `error_message`에 '생성 불가'와 사유 |
| API 호출 실패(상장·상장폐지 모두) | 기존 임베딩을 덮어쓰지 않는다 | `error_type` `TRANSIENT_CALL`(①). 다음 `EMBEDDING` 실행에서 다시 시도한다 |
| 상장, 구성종목명이 없음(입력 누락) | 지금과 같다(만들지 않고 다음 실행에서 다시 본다) | 이 초안에서 바꾸지 않는다 |

- `job_name`은 `EMBEDDING`, `base_date`는 그 `EMBEDDING` 실행의 기준일(목표 거래일)이다. 상태 조회(`BatchStatusService`)가 `EMBEDDING`을 목표 거래일로 읽는 것과 맞춘다. `generateAll`이 기준일을 받는다.
- '생성 불가'에 ④를 쓰는 이유: ④는 다시 부르지 않는 확인용 기록이라는 뜻으로 ETFro·KRX에서 이미 쓴다. `erd.md`도 '④ 검증 제외와 임베딩 생성 불가는 확인용으로 남긴다'고 적었다. 새 `error_type`을 만들지 않는다. `EMBEDDING`의 ④는 '생성 불가'만 뜻한다.
- 성공하면 그 종목의 `EMBEDDING` 행을 기준일과 관계없이 지운다. 실패한 날과 성공한 날의 기준일이 다를 수 있기 때문이다.

### 재시도하지 않는 조건

- `job_name = 'EMBEDDING'`, `error_type = 'VALIDATION'`이고 `base_date`가 그 종목의 `etf.delisted_detected_on` 이상인 행이 하나라도 있는 상장폐지 종목은 다시 처리하지 않고, 새 행도 쓰지 않는다. 지금 폐지 기간에는 스냅샷이 더 쌓이지 않으므로 다시 봐도 결과가 같다.
- 감지일보다 앞선 ④ 행은 이전 폐지 기간의 기록이라 막지 않는다. ④ 행은 상장폐지 상태에서만 쓰고 그 실행의 기준일은 감지일 이후다. 되돌리기는 감지일을 지우고, 다시 상장폐지되면 새 감지일이 생긴다. 그래서 재상장 중 쌓인 새 스냅샷으로 다시 판단한다. 기록을 지우지 않고 확인용으로 남긴다.
- 되돌리기로 상장 상태가 되면 상장 ETF로 처리한다. 남은 ④ 행이 상장 ETF의 처리를 막지 않고, 임베딩을 만들면 지운다.

### 함께 고칠 것

- `EtfEmbeddingService` Javadoc의 "상장폐지 ETF는 다루지 않는다"와 `findSources` 주석을 위 규칙으로 고친다.
- `EtfEmbeddingBatchResult`에 '생성 불가' 종목을 따로 돌려준다. `EMBEDDING` 이력의 `PARTIAL` 판정은 `etf-data/10`이 이 결과로 한다.
- GLOSSARY에 '임베딩 생성 불가'를 코드에 쓰기 전에 추가한다.
- 더미 데이터(`backend/dummy-data/R__etf.sql`)의 스냅샷 `base_date`를 `holdings_as_of`에서 `etfro_last_success_date`로 바꾸고, `DummyEtfDataTest.fillsBaseDates`의 스냅샷 날짜 검증도 `holdings_as_of`가 아니라 `etfro_last_success_date`와 같은지 보게 바꾼다. 수집 코드(`EtfroProductStore`)는 스냅샷을 목표 거래일(성공하면 `etfro_last_success_date`가 되는 날)에 쓴다. 지금 더미는 상장 ETF의 `etfro_last_success_date`가 공개 기준일 `@d0`인데 스냅샷은 `holdings_as_of`(`@d1`)에 넣어, 위 규칙으로는 상장 ETF가 모두 입력 누락이 된다.

## 수용 기준

예시 값은 모두 가짜다(종목 `T00001`, 기초지수명 `테스트 지수`, 구성종목 `테스트 종목 A`).

- [ ] 상장 ETF의 입력 텍스트 구성종목명은 `base_date`가 `etf.etfro_last_success_date`인 스냅샷 행에서 `holding_rank` 순으로 읽는다. 다른 날짜의 스냅샷은 쓰지 않는다.
- [ ] 상장 ETF의 `etfro_last_success_date`에 스냅샷 행이 없고(빈 `top[]`) 이전 날짜에는 있으면, 이전 날짜 이름으로 만들지 않고 입력 누락으로 처리한다(임베딩 API를 부르지 않는다).
- [ ] 상장폐지 ETF는 공개 기준일 이하 가장 최근 `base_date`의 스냅샷 행을 읽는다. 마지막 ETFro 성공일에 행이 없으면 그 이전 날짜의 행을 쓰고, 공개 기준일보다 뒤의 행은 쓰지 않는다.
- [ ] 스냅샷에서 `code`가 비었거나 이름에 '현금'·'설정현금액'이 든 행은 빠진다. 이름에 '선물'만 든 행은 남는다.
- [ ] 상장 ETF의 처리(새로 만들기, 해시가 바뀌면 다시 만들기, 같으면 재사용)는 출처만 빼고 지금과 같다.
- [ ] 상장폐지 ETF에 임베딩이 없고 마지막 스냅샷에 쓸 이름이 있으면, 기초지수명과 그 이름으로 만든 입력 텍스트로 임베딩이 저장된다.
- [ ] 위 경우 `index_name_krx`가 비어 있으면 `index_name_etfro`를 기초지수명으로 쓴다.
- [ ] 상장폐지 ETF에 임베딩이 없고 스냅샷이 없거나 쓸 이름이 없으면 임베딩 API를 부르지 않고 `batch_failed_item`에 (`EMBEDDING`, 기준일, 종목, `VALIDATION`) 행이 남는다. `error_message`에 '생성 불가'가 들어간다.
- [ ] 지금 폐지 기간(`base_date` ≥ `delisted_detected_on`)의 '생성 불가' 행이 다른 기준일에 이미 있는 상장폐지 종목은 다음 실행에서 임베딩 API를 부르지 않고 새 행도 쓰지 않는다.
- [ ] 감지일보다 앞선 '생성 불가' 행만 있는 상장폐지 종목(재상장 뒤 다시 상장폐지)은 다시 판단해, 스냅샷에 쓸 이름이 있으면 임베딩을 만든다.
- [ ] 이전 임베딩이 있는 상장폐지 ETF는 입력 텍스트가 달라져도 임베딩 API를 부르지 않고 저장된 벡터·해시·생성 시각이 그대로다.
- [ ] 임베딩 API 호출이 실패하면 상장·상장폐지 모두 `batch_failed_item`에 `TRANSIENT_CALL` 행이 남고, 다음 실행에서 다시 부른다.
- [ ] 다시 불러 성공하면 그 종목의 `EMBEDDING` 행이 이전 기준일 것까지 지워진다.
- [ ] 되돌리기로 상장 상태가 된 종목은 '생성 불가' 행이 있어도 상장 ETF로 처리된다.
- [ ] 결과 객체가 '생성 불가' 종목을 API 실패 종목과 따로 돌려준다.
- [ ] 더미 DB(`dummy` 프로필)에서 `generateAll`을 돌리면 상장 더미 ETF가 입력 누락 없이 스냅샷 이름으로 읽힌다.

## Comments

- 2026-12-14: 미결 실측 C9 결과로 만들었다. 상장폐지 종목의 ETFro JSON에는 지수명·구성종목이 없고 약 4개월 뒤 404가 된다. KRX Open API에는 구성종목이 없다. 그래서 외부에서 다시 받지 않고 저장한 값만 쓴다.
- 2026-12-14: PR #252 2차 리뷰에서 상장폐지 임베딩 입력을 `etf_holding`이 아니라 상장 중 마지막 상위 10종목 스냅샷으로 바꿨다. MVP-L09가 `holdings.top[]` 기준이기 때문이다. 상장 ETF도 지금은 `etf_holding`을 읽어 MVP-L09와 출처가 달라서, 이 초안에서 함께 스냅샷으로 맞춘다. 상장·상장폐지가 같은 테이블을 읽게 된다(읽는 날짜는 아래 CodeRabbit 리뷰 기록대로 다르다).
- 2026-12-14: 출처를 바꾸면 `name_ko` 대신 `name`을 쓰게 되는 종목(해외 구성종목 등)과 `top[]`·`items[]` 순서가 다른 종목은 입력 텍스트 해시가 바뀌어 다음 실행에서 한 번 다시 만들어진다. 해시 비교 규칙대로이며 따로 막지 않는다. 더미 DB(`R__etf.sql`)에도 스냅샷 행이 있지만 기준일이 달라 '함께 고칠 것'대로 맞춰야 읽힌다.
- 2026-12-14: PR #255 CodeRabbit 리뷰. 처음에는 상장·상장폐지 모두 '공개 기준일 이하 가장 최근 스냅샷'을 읽게 적었다. 수집 코드는 빈 `top[]`이면 그날 행을 쓰지 않아, 상장 ETF가 입력 누락 대신 지난 이름으로 임베딩을 만들 수 있었다. 그래서 상장 ETF는 공개된 ETFro 마지막 성공일의 행만 읽게 고쳤다. 지금 코드가 빈 `items[]`이면 `etf_holding`을 비워 입력 누락으로 보는 것과 같은 방식이다. 상장폐지 ETF는 배치 설계대로 이전 기준일의 행까지 쓴다.
- 2026-12-14: 지금 수집 코드(`EtfroProductDetailParser`)는 이름의 '선물'로도 현금·파생을 가른다. 이 구분을 고치는 일은 `etf-data/11`이 한다. 이 초안은 `is_cash_or_derivative`가 없는 스냅샷에 필드 매핑의 기준을 직접 적용한다.
- 2026-12-14: `etf-data/10`(자동 실행과 재시도)이 `EMBEDDING` 작업으로 `generateAll`을 부르고 이력을 남긴다. 그 초안의 "'생성 불가' 종목은 다시 처리하지 않는다"는 이 초안이 만든다. 그래서 `etf-data/10`의 `_blocked_by`에 이 초안을 넣었다. 이 초안은 `generateAll(기준일)`과 `batch_failed_item` 기록까지만 하고 스케줄·`batch_run_log`는 건드리지 않는다.
- 2026-12-14: 상장 ETF의 입력 누락을 `batch_failed_item`에 어떤 `error_type`으로 남길지는 정하지 않았다. 상장 중에는 다음 수집에서 스냅샷이 쌓일 수 있어 '생성 불가'와 다르다. 필요하면 따로 초안을 만든다.
- 2026-12-14: PR #255 CodeRabbit 2차 리뷰. ① 더미 스냅샷이 `holdings_as_of`에 들어 있어 상장 ETF 규칙(`etfro_last_success_date`의 행)으로 읽히지 않는다. 빈 최신 스냅샷을 입력 누락으로 보는 규칙은 두고, 더미 스냅샷 기준일을 수집 코드와 같게 고치도록 '함께 고칠 것'과 수용 기준에 넣었다. ② 재상장 전 ④ 행이 다시 상장폐지된 뒤에도 처리를 막았다. 재시도 제외를 지금 폐지 기간(`base_date` ≥ `delisted_detected_on`)의 ④ 행으로 좁혔다. 행을 지우는 방식은 확인용 기록이 사라지고 재상장 때 지울 곳(감지 코드)이 늘어서 쓰지 않았다.
- 2026-12-14: PR #255 CodeRabbit 3차 리뷰. ① 재폐지 종목을 다시 판단하는 규칙이 배치 설계 `batch_failed_item` 설명과 `etf-data/10` 수용 기준의 "'생성 불가'는 재처리하지 않는다"와 어긋나 보여, 두 곳에 '지금 폐지 기간의 행만 본다'를 넣었다. ② 더미 스냅샷 기준일을 바꾸면 `DummyEtfDataTest`의 날짜 검증(스냅샷 = `holdings_as_of`)이 깨지므로 그 검증 변경도 '함께 고칠 것'에 넣었다. #251(PR #252)이 develop에 머지되어 `_blocked_by`를 비웠다.
