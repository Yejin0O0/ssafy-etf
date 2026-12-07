---
요구사항 ID: "없음 (개발 환경)"
대분류: "개발 환경"
중분류: "더미 데이터"
소분류: "더미 DB 구성"
기능: "더미 DB와 dummy 프로필"
기능 설명: "배치를 돌리지 않고도 ETF 목록과 상세 화면을 개발할 수 있게, 운영 DB와 완전히 떨어진 더미 DB를 dummy 프로필로 띄운다."
제한사항: "운영 코드(Java)는 더미를 알지 않는다. 더미 데이터 파일은 운영 jar와 이미지에 들어가지 않는다. local·prod 프로필의 동작은 바뀌지 않는다. 더미 데이터는 실제 KRX·ETFro 값을 쓰지 않는다."
접근권한: "개발자"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 더미 DB와 dummy 프로필

## 무엇을 만드는가

배치가 생기기 전에도 목록·상세 화면을 볼 수 있게 더미 DB를 따로 둔다. 운영에 쓸 DB(`etf`)와 데이터·설정·패키지를 모두 나눈다.

- **DB**: `backend/compose.yaml`에 `mysql-dummy` 서비스를 더한다. compose `profiles: ["dummy"]`로 두어 `docker compose --profile dummy up -d`일 때만 뜬다. 데이터베이스 `etf_dummy`, 포트 `127.0.0.1:3307`, 볼륨 `mysql-dummy-data`를 따로 쓴다. 계정은 `backend/.env`의 `DB_USERNAME`·`DB_PASSWORD`를 그대로 쓴다.
- **설정**: `application-dummy.yml`을 만든다. 실행은 `SPRING_PROFILES_ACTIVE=dummy`다.
  - datasource는 `${DUMMY_DB_URL:jdbc:mysql://localhost:3307/etf_dummy?...}`다. 기본값은 Docker의 3307이고, MySQL을 직접 설치한 사람은 `backend/.env`에 `DUMMY_DB_URL`로 `localhost:3306/etf_dummy`를 준다. `.env.example`에 빈 항목과 설명을 더한다.
  - `spring.flyway.locations`는 `classpath:db/migration, filesystem:dummy-data`다. 스키마는 운영과 같은 마이그레이션을 쓰고, 더미 데이터만 더한다.
  - 배치 자동 실행을 끈다(`etf.batch.enabled: false`).
- **더미 데이터 위치**: `backend/dummy-data/`. `src/main/resources` 밖이라 jar와 Docker 이미지에 들어가지 않는다. 파일은 repeatable 마이그레이션(`R__*.sql`)으로 쓴다. 스키마 버전 번호(`V`)와 부딪치지 않고, 파일이 바뀌면 다시 적용된다. 다시 적용돼도 안전하게 `INSERT ... ON DUPLICATE KEY UPDATE`로 쓴다.
- **배치 끄기**: 배치 스케줄러는 `@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)`로 켜고 끈다. `@Profile("!dummy")`처럼 더미 이름을 코드에 쓰지 않는다. 배치 스케줄러가 아직 없으면 설정값과 규칙만 문서에 남긴다.
- **문서**: 같은 PR에서 고친다.
  - [BE 컨벤션](../../../docs/conventions/backend.md) 9절: 프로필이 `local`·`prod` 두 가지라는 문장에 `dummy`를 더한다.
  - [architecture.md](../../../docs/design/architecture.md): 로컬 구성과 '환경 분리(local / prod 프로필)' 문장에 더미 DB와 `dummy`를 더한다.
  - [로컬 DB 구축](../../../docs/conventions/local-db.md): 더미 DB 띄우기·지우기(`docker compose --profile dummy down`, 볼륨 삭제)와 dummy 프로필 실행 방법. 직접 설치한 MySQL이면 처음 한 번 `CREATE DATABASE etf_dummy`와 `GRANT ... ON etf_dummy.*`를 실행한다는 것도 적는다. 테이블은 어느 방식이든 Flyway가 만든다.
  - [GLOSSARY](../../../GLOSSARY.md): '더미 데이터'를 코드에 쓰기 전에 추가한다.
  - ADR: 더미 DB를 운영 DB와 분리한 결정. 손으로 쓴 가짜 데이터 SQL은 [ADR 0029](../../../docs/adr/0029-no-db-dump-restore.md)의 덤프 복원이 아니라는 점을 적는다.

## 수용 기준

- [ ] `docker compose up -d`(프로필 없이)로는 `mysql-dummy`가 뜨지 않는다.
- [ ] `docker compose --profile dummy up -d` 뒤 `SPRING_PROFILES_ACTIVE=dummy`로 BE를 켜면 `etf_dummy`에 운영과 같은 스키마가 만들어지고 `dummy-data/`의 SQL이 적용된다.
- [ ] dummy 프로필로 켜면 배치가 등록되지 않는다.
- [ ] local 프로필로 켜면 `etf`(3306)에 붙고, `dummy-data/`의 SQL은 적용되지 않는다(`flyway_schema_history`에 `R__` 행이 없다).
- [ ] 빌드한 jar 안에 `dummy-data/` 파일이 없다.
- [ ] `backend/src/main/java` 아래에 "dummy" 문자열이 없다.
- [ ] 더미 DB 볼륨을 지워도 `etf` DB는 그대로다.
- [ ] `DUMMY_DB_URL`을 주면 그 주소의 더미 DB에 붙는다.

## Comments

- 2026-12-07: 배치 구현 전에 목록·상세 화면을 보기 위해 만든다. 더미 데이터 자체는 02에서 채운다.
