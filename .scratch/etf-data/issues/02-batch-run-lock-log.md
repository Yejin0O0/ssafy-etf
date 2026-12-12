---
요구사항 ID: "없음 (배치 기반)"
대분류: "ETF 데이터"
중분류: "배치 운영"
소분류: "실행 잠금·수집 이력"
기능: "배치 실행 잠금과 수집 이력"
기능 설명: "모든 배치 작업이 하나의 실행 잠금을 쓰고, 작업마다 상태·건수·실패 사유를 batch_run_log와 batch_failed_item에 남긴다."
제한사항: "단일 Spring Boot 인스턴스 전제. RUNNING 조회만으로 동시 실행을 막지 않는다. 테이블은 erd.md 8절(batch_run_log, batch_failed_item, market_holiday)을 Flyway 마이그레이션으로 만든다. 실제 API로 받은 KRX·ETFro 수치와 응답 내용은 코드·테스트·커밋·Issue·PR·리뷰에 표시하지 않는다. 테스트는 가짜 응답으로 만든다(CONTRIBUTING '스크린샷과 데이터')."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 배치 실행 잠금과 수집 이력

## 무엇을 만드는가

이후 수집·공개 작업이 모두 쓰는 기반이다. 규칙은 [배치 설계](../../../docs/design/data-pipeline.md)의 '수집 이력', '작업 상태와 복구', '동시 실행 방지'를 따른다.

- 마이그레이션: `batch_run_log`, `batch_failed_item`, `market_holiday`([erd.md](../../../docs/design/erd.md) 8절). 만들면 8절의 해당 행을 확정으로 바꾼다.
- 공통 실행 잠금: 확인과 획득을 원자적으로 하고, 성공·실패·예외 뒤 반드시 푼다. 이미 실행 중이면 새 작업을 시작하지 않고 현재 실행 정보를 돌려준다.
- 이력: (`job_name`, `base_date`)마다 한 행을 두고 재실행하면 갱신한다. 상태는 `RUNNING`·`SUCCESS`·`PARTIAL`·`FAILED`.
- heartbeat: 실행 중 1분마다 `heartbeat_at`을 갱신한다. 서버가 다시 켜지면 남은 `RUNNING`을 `FAILED`(서버 종료로 중단)로 바꾼다.

## 수용 기준

- [ ] 잠금을 가진 실행이 있을 때 두 번째 실행 요청은 시작되지 않고 실행 중 정보를 받는다.
- [ ] 작업이 예외로 끝나도 잠금이 풀려 다음 실행이 시작된다.
- [ ] 같은 (`job_name`, `base_date`)로 다시 실행하면 이력 행이 하나로 유지되고 상태·건수가 갱신된다.
- [ ] 서버 시작 때 남아 있던 `RUNNING` 행이 `FAILED`가 되고 사유에 서버 종료로 중단됐다고 남는다.
- [ ] 실행 중에는 `heartbeat_at`이 1분마다 갱신된다.
- [ ] 실패 종목을 `batch_failed_item`에 쓰고, 다시 받아 성공하면 그 행이 지워진다.

## Comments

- 2026-12-12: #172에서 [배치 설계](../../../docs/design/data-pipeline.md)를 구현 단위로 나눠 썼다.
