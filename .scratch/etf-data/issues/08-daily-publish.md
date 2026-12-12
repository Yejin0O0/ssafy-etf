---
요구사항 ID: "MVP-L01, MVP-D07"
대분류: "ETF 데이터"
중분류: "공개"
소분류: "공개본 전환"
기능: "공개본 전환"
기능 설명: "같은 목표 거래일의 KRX·ETFro 수집·검증과 위험 수준 계산이 모두 성공하면 준비 테이블을 한 트랜잭션으로 공개 테이블에 옮기고 공개 기준일을 바꾼다."
제한사항: "RENAME TABLE은 쓰지 않는다. 공개 테이블에서 행을 지우지 않는다(etf_holding만 종목별 DELETE 뒤 INSERT). 공개가 실패하면 마지막 공개본을 유지한다. 현재 시세(종가 미갱신 포함)를 다시 만드는 일은 etf-list/01이 맡고 이 공개 트랜잭션 안에서 부른다. 임베딩 실패는 공개를 막지 않는다. 실제 API로 받은 KRX·ETFro 값은 코드·테스트·커밋·Issue·PR·리뷰에 표시하지 않는다. 테스트는 가짜 응답으로 만든다(CONTRIBUTING '스크린샷과 데이터')."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: [04, 06, 07, "etf-recommendation/01", "etf-list/01"]
---

# 공개본 전환

## 무엇을 만드는가

[ADR 0030](../../../docs/adr/0030-published-data-split-hybrid.md)과 [배치 설계](../../../docs/design/data-pipeline.md)의 '성공 기준', '저장 방식'을 구현한다. 이력은 `DAILY_PUBLISH`.

- 공개 조건: 같은 목표 거래일의 `KRX_DAILY`·`ETFRO_DAILY`·`RISK_CALC`가 모두 성공. 개별 작업 성공이나 KRX 누락분 채우기만으로 공개하지 않는다.
- 공개 트랜잭션: 준비 테이블 6개 → 공개 테이블(`INSERT ... ON DUPLICATE KEY UPDATE`), 보수가 바뀐 종목은 `etf_fee_change`에 기록, `publish_state` 갱신.

## 수용 기준

- [ ] 세 작업 중 하나라도 성공하지 않았으면 공개하지 않고 공개 기준일이 그대로다.
- [ ] 공개 트랜잭션 중간에 오류가 나면 공개 테이블과 `publish_state`가 하나도 바뀌지 않는다.
- [ ] 공개가 끝나면 준비 테이블의 행이 공개 테이블에 upsert로 반영되고(`etf_holding`은 종목별로 통째로 바뀐다), 공개 기준일이 목표 거래일이 된다. `etf_holding`을 뺀 공개 테이블에서 준비 테이블에 없는 행(지난 분배금, 상장폐지 종목)은 그대로 남는다. `etf_holding`은 준비 테이블에 있는 종목에 한해 그 종목의 행 전체가 준비 테이블 행으로 바뀐다(줄어든 순위는 지워진다).
- [ ] 보수가 바뀐 종목만 `etf_fee_change`에 한 건씩 남는다.
- [ ] 상장폐지 종목과 지난 분배금 행은 공개 뒤에도 남는다.
- [ ] 공개 전에는 사용자 조회가 새 기준일의 시세 행과 준비 테이블 값을 읽지 않는다.
- [ ] 이미 `DAILY_PUBLISH`가 `SUCCESS`인 목표 거래일은 다시 공개하지 않는다.

## Comments

- 2026-12-12: #172에서 [배치 설계](../../../docs/design/data-pipeline.md)를 구현 단위로 나눠 썼다.
