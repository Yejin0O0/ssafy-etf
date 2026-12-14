---
요구사항 ID: "MVP-L09"
대분류: "추천"
중분류: "개인화"
소분류: "임베딩"
기능: "상장폐지 ETF 임베딩을 저장한 구성종목으로 생성"
기능 설명: "상장 중에 임베딩을 만들지 못하고 상장폐지된 ETF도 저장한 구성종목이 있으면 임베딩을 만든다. 만들 수 없으면 '생성 불가'로 기록하고 다시 시도하지 않는다."
제한사항: "대상은 이전 임베딩이 없는 상장폐지 ETF다. 이전 임베딩이 있는 상장폐지 ETF는 건드리지 않는다. 외부 API(KRX·ETFro)를 다시 부르지 않고 공개 테이블의 값만 읽는다. 실패 기록은 batch_failed_item(job_name EMBEDDING)에 남긴다. 실제 API로 받은 KRX·ETFro 수치와 응답 내용은 코드·테스트·커밋·Issue·PR·리뷰에 표시하지 않는다. 테스트는 가짜 값으로 만든다(CONTRIBUTING '스크린샷과 데이터')."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: ["#251"]
---

# 상장폐지 ETF 임베딩을 저장한 구성종목으로 생성

## 무엇을 만드는가

[배치 설계](../../../docs/design/data-pipeline.md) '임베딩 누락·모델 변경'의 상장폐지 규칙과 '수집 이력'의 `batch_failed_item` 규칙을 `EtfEmbeddingService`에 구현한다. 문서 규칙은 #251(PR #252)에서 고쳤다.

### 지금 코드의 문제

- `EtfEmbeddingMapper.xml`의 `findSources`가 `listing_status = 'LISTED'`만 읽는다. 상장 중에 임베딩을 만들지 못한 채(입력 누락, API 실패) 상장폐지된 ETF는 다시 만들어지지 않는다.
- 그런 ETF도 구성종목은 남아 있다. 상장폐지 종목은 준비 테이블(`etf_staging`)에 남고 ETFro를 다시 부르지 않아 `etf_holding_staging`에 마지막 구성종목이 그대로 있다. 공개(`DailyPublishMapper`)가 이 행으로 `etf_holding`을 다시 쓰므로 공개 테이블에도 마지막 구성종목이 남는다.
- `generateAll`은 입력 누락·API 실패를 로그와 결과 객체(`EtfEmbeddingBatchResult`)로만 돌려준다. `batch_failed_item`에 쓰지 않아 '생성 불가'가 어디에도 남지 않는다.

### 대상과 입력

- 상장 ETF: 지금과 같다.
- 상장폐지 ETF: `etf_embedding` 행이 없는 종목만 대상이다. 이전 임베딩이 있으면 해시를 비교하지 않고 그대로 둔다(마지막 임베딩 보존, MVP-L09). 모델 교체 때의 재생성은 다루지 않는다(배치 설계 '임베딩 누락·모델 변경').
- 입력 텍스트는 상장 ETF와 같은 규칙(`EtfEmbeddingText`)으로 만든다. 기초지수명은 `etf.index_name_krx`, 비어 있으면 `etf.index_name_etfro`다. 구성종목명은 `etf_holding`에서 현금·파생을 뺀 행을 `holding_rank` 순으로 쓴다. 외부 API를 다시 부르지 않는다.

### 결과별 처리

| 경우 | 처리 | `batch_failed_item` |
|---|---|---|
| 상장폐지, 임베딩 없음, 입력 텍스트를 만들 수 있음 | 임베딩을 만들어 저장한다 | 이 종목의 `EMBEDDING` 행을 지운다 |
| 상장폐지, 임베딩 없음, 현금·파생을 뺀 구성종목명이 없음 | '생성 불가'. 만들지 않는다 | `error_type` `VALIDATION`(④), `error_message`에 '생성 불가'와 사유 |
| API 호출 실패(상장·상장폐지 모두) | 기존 임베딩을 덮어쓰지 않는다 | `error_type` `TRANSIENT_CALL`(①). 다음 `EMBEDDING` 실행에서 다시 시도한다 |
| 상장, 구성종목명이 없음(입력 누락) | 지금과 같다(만들지 않고 다음 실행에서 다시 본다) | 이 초안에서 바꾸지 않는다 |

- `job_name`은 `EMBEDDING`, `base_date`는 그 `EMBEDDING` 실행의 기준일(목표 거래일)이다. 상태 조회(`BatchStatusService`)가 `EMBEDDING`을 목표 거래일로 읽는 것과 맞춘다. `generateAll`이 기준일을 받는다.
- '생성 불가'에 ④를 쓰는 이유: ④는 다시 부르지 않는 확인용 기록이라는 뜻으로 ETFro·KRX에서 이미 쓴다. `erd.md`도 '④ 검증 제외와 임베딩 생성 불가는 확인용으로 남긴다'고 적었다. 새 `error_type`을 만들지 않는다. `EMBEDDING`의 ④는 '생성 불가'만 뜻한다.
- 성공하면 그 종목의 `EMBEDDING` 행을 기준일과 관계없이 지운다. 실패한 날과 성공한 날의 기준일이 다를 수 있기 때문이다.

### 재시도하지 않는 조건

- `job_name = 'EMBEDDING'`, `error_type = 'VALIDATION'` 행이 기준일과 관계없이 하나라도 있는 상장폐지 종목은 다시 처리하지 않고, 새 행도 쓰지 않는다. 상장폐지 종목의 구성종목은 다시 바뀌지 않으므로 다시 봐도 결과가 같다.
- 되돌리기로 상장 상태가 되면 상장 ETF로 처리한다. 남은 ④ 행이 상장 ETF의 처리를 막지 않고, 임베딩을 만들면 지운다.

### 함께 고칠 것

- `EtfEmbeddingService` Javadoc의 "상장폐지 ETF는 다루지 않는다"를 위 규칙으로 고친다.
- `EtfEmbeddingBatchResult`에 '생성 불가' 종목을 따로 돌려준다. `EMBEDDING` 이력의 `PARTIAL` 판정은 `etf-data/10`이 이 결과로 한다.
- GLOSSARY에 '임베딩 생성 불가'를 코드에 쓰기 전에 추가한다.

## 수용 기준

예시 값은 모두 가짜다(종목 `T00001`, 기초지수명 `테스트 지수`, 구성종목 `테스트 종목 A`).

- [ ] 상장폐지 ETF에 임베딩이 없고 `etf_holding`에 현금·파생이 아닌 구성종목이 있으면, 기초지수명과 그 구성종목명으로 만든 입력 텍스트로 임베딩이 저장된다.
- [ ] 위 경우 `index_name_krx`가 비어 있으면 `index_name_etfro`를 기초지수명으로 쓴다.
- [ ] 상장폐지 ETF에 임베딩이 없고 구성종목이 없거나 모두 현금·파생이면 임베딩 API를 부르지 않고 `batch_failed_item`에 (`EMBEDDING`, 기준일, 종목, `VALIDATION`) 행이 남는다. `error_message`에 '생성 불가'가 들어간다.
- [ ] '생성 불가' 행이 다른 기준일에 이미 있는 상장폐지 종목은 다음 실행에서 임베딩 API를 부르지 않고 새 행도 쓰지 않는다.
- [ ] 이전 임베딩이 있는 상장폐지 ETF는 구성종목이 바뀌어 있어도 임베딩 API를 부르지 않고 저장된 벡터·해시·생성 시각이 그대로다.
- [ ] 임베딩 API 호출이 실패하면 상장·상장폐지 모두 `batch_failed_item`에 `TRANSIENT_CALL` 행이 남고, 다음 실행에서 다시 부른다.
- [ ] 다시 불러 성공하면 그 종목의 `EMBEDDING` 행이 이전 기준일 것까지 지워진다.
- [ ] 상장 ETF의 처리(새로 만들기, 해시가 바뀌면 다시 만들기, 같으면 재사용)는 지금과 같다.
- [ ] 되돌리기로 상장 상태가 된 종목은 '생성 불가' 행이 있어도 상장 ETF로 처리된다.
- [ ] 결과 객체가 '생성 불가' 종목을 API 실패 종목과 따로 돌려준다.

## Comments

- 2026-12-14: 미결 실측 C9 결과로 만들었다. 상장폐지 종목의 ETFro JSON에는 지수명·구성종목이 없고 약 4개월 뒤 404가 된다. KRX Open API에는 구성종목이 없다. 그래서 외부에서 다시 받지 않고 저장한 구성종목만 쓴다. PR #252 리뷰에서 저장한 구성종목을 재사용하도록 배치 설계를 고쳤다.
- 2026-12-14: `etf-data/10`(자동 실행과 재시도)이 `EMBEDDING` 작업으로 `generateAll`을 부르고 이력을 남긴다. 그 초안의 "'생성 불가' 종목은 다시 처리하지 않는다"는 이 초안이 만든다. 그래서 `etf-data/10`의 `_blocked_by`에 이 초안을 넣었다. 이 초안은 `generateAll(기준일)`과 `batch_failed_item` 기록까지만 하고 스케줄·`batch_run_log`는 건드리지 않는다.
- 2026-12-14: 상장 ETF의 입력 누락을 `batch_failed_item`에 어떤 `error_type`으로 남길지는 정하지 않았다. 상장 중에는 구성종목이 다음 수집에서 들어올 수 있어 '생성 불가'와 다르다. 필요하면 따로 초안을 만든다.
