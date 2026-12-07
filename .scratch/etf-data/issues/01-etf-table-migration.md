---
요구사항 ID: "MVP-L01, MVP-D01, MVP-D03, MVP-D04, MVP-D05, MVP-D06, MVP-D07"
대분류: "ETF 데이터"
중분류: "테이블"
소분류: "마이그레이션"
기능: "ETF 데이터 테이블 마이그레이션"
기능 설명: "ETF 목록·상세·추천·배치가 함께 쓰는 ETF 데이터 테이블을 Flyway 마이그레이션으로 만든다. 데이터는 넣지 않는다."
제한사항: "erd.md 7절과 8절의 publish_state를 따른다. 공개본은 ADR 0030(혼합)대로 나눈다. 7절 칼럼은 팀이 확인하며 만든다(A16 ⑤). 배치 운영 테이블(batch_run_log, batch_failed_item, market_holiday)은 배치 초안이 만든다. 이미 적용된 V 파일은 고치지 않는다."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-human
_blocked_by: ["#7"]
---

# ETF 데이터 테이블 마이그레이션

## 무엇을 만드는가

배치 구현과 떼어 테이블만 먼저 만든다. 더미 데이터(`dummy-data/02`)와 목록·상세 API가 배치 없이 이 테이블을 쓸 수 있다. 배치는 나중에 이 테이블에 쓰기만 한다.

- 마이그레이션 파일: `backend/src/main/resources/db/migration/V<N>__create_etf_data_tables.sql`. `N`은 develop의 마지막 V 번호 다음이다(인증 V1은 `feature/7`).
- 만드는 테이블([erd.md](../../../docs/design/erd.md) 7절, 8절):
  - `etf`, `etf_price_daily`, `etf_current_price`
  - `etf_fee`, `etf_fee_change`
  - `etf_holding`, `etf_holding_top10_snapshot`
  - `etf_distribution`, `etf_risk_level`, `etf_embedding`
  - 준비 테이블 6개: `etf_staging`, `etf_current_price_staging`, `etf_fee_staging`, `etf_holding_staging`, `etf_distribution_staging`, `etf_risk_level_staging`([ADR 0030](../../../docs/adr/0030-published-data-split-hybrid.md)). 공개 테이블과 칼럼·키가 같고 FK는 두지 않는다.
  - `publish_state`
- 칼럼 타입과 인덱스를 정한다. 금액·비중은 `BIGINT`·`DECIMAL`로 두고, 비율의 원본 단위(퍼센트인지 소수인지)를 마이그레이션 주석에 적는다.
- 종목코드는 6자리 문자열로 앞자리 0을 보존한다(`ticker`).
- 마이그레이션을 만들면 erd.md 7절을 확정으로 바꾸고, 스키마 원본이 마이그레이션 파일이라고 적는다.

## 수용 기준

- [ ] 빈 DB에서 BE를 켜면 위 테이블이 모두 만들어진다.
- [ ] 키·유니크·FK가 erd.md 7절과 같다.
- [ ] 준비 테이블은 짝이 되는 공개 테이블과 칼럼·키가 같고 FK가 없다.
- [ ] local 프로필(`etf`)과 dummy 프로필(`etf_dummy`)에 같은 스키마가 만들어진다.
- [ ] 마이그레이션에 데이터 INSERT가 없다.
- [ ] 이 마이그레이션은 배치 코드 없이 적용된다.

## Comments

- 2026-12-07: 배치 전에 목록·상세를 더미 데이터로 보기 위해 테이블만 먼저 뗐다. 원래는 `etf-recommendation/01`과 `etf-list/01`이 테이블과 배치를 함께 다뤘다.
- 2026-12-07: needs-info. [미결 목록](../../../etf-docs-open-items.md) A16 ⑤(7절 확정과 공개본 분리 방식)를 이 초안보다 먼저 정해야 한다. 분리 방식에 따라 준비용 테이블과 `publish_state`가 바뀐다.
- 2026-12-07: 공개본 분리 방식을 혼합으로 정했다([ADR 0030](../../../docs/adr/0030-published-data-split-hybrid.md)). 남은 일은 7절 칼럼을 팀이 확인하는 것이라 ready-for-human으로 바꿨다.
