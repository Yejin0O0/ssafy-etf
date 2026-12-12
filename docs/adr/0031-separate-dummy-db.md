# 0031. 더미 데이터는 운영 DB와 떨어진 더미 DB에 dummy 프로필로만 넣는다

- 상태: Accepted
- 날짜: 2026-12-08
- 영역: Architecture
- 담당:
- 관련: Issue #27, ADR 0007, ADR 0029, ADR 0030, [BE 컨벤션](../conventions/backend.md) 9절, [로컬 DB 구축](../conventions/local-db.md) 10절

## 맥락

- MVP는 ETF 데이터를 배치 대신 [더미 데이터](../../GLOSSARY.md)로 채워 목록·상세·추천 화면을 먼저 만든다.
- KRX·ETFro 데이터는 비공개 시연에만 쓸 수 있고, 외부 게시와 제3자 제공을 할 수 없다([data/sources.md](../data/sources.md)). 실제 데이터를 적재한 DB로 띄운 화면은 Issue·PR·문서 스크린샷에 쓸 수 없다([CONTRIBUTING.md](../../CONTRIBUTING.md#스크린샷과-데이터)).
- 더미 데이터가 운영에 쓸 DB(`etf`)나 운영 jar에 섞이면, 시연 때 가짜 ETF가 실제 데이터처럼 보이거나 배치 결과와 섞인다.
- 운영 코드가 "더미인지"를 알면 더미 전용 분기가 운영 경로에 남는다.

## 결정

더미 DB `etf_dummy`와 `dummy` 프로필은 한 묶음이다. 더미 DB는 `dummy` 프로필로만 켜고, `dummy` 프로필은 더미 DB에만 붙는다. 목적은 서로 이어진 세 가지다.

1. 배치 없이 화면을 먼저 만든다.
2. 그래서 가짜 데이터만 담는다. 실제 KRX·ETFro 데이터를 넣으면 제3자 제공 금지를 어긴다.
3. 가짜 데이터만 담기 때문에 이 화면으로 스크린샷을 찍어 GitHub에 올릴 수 있다.

실제 서비스는 운영 DB `etf`에 KRX·ETFro API로 적재한다([data-pipeline.md](../design/data-pipeline.md)). 더미 데이터는 운영 DB와 데이터·설정·패키지를 모두 나눈다.

- **DB**: 더미 DB `etf_dummy`를 따로 둔다. Docker는 `backend/compose.yaml`의 `mysql-dummy` 서비스(compose 프로필 `dummy`, `127.0.0.1:3307`, 볼륨 `mysql-dummy-data`)로, 직접 설치한 MySQL은 같은 서버에 `etf_dummy` 데이터베이스를 하나 더 만든다.
- **설정**: Spring 프로필 `dummy`(`application-dummy.yml`)로만 더미 DB에 붙는다. 주소는 `DUMMY_DB_URL`, 기본값은 Docker의 3307이다.
- **데이터**: `backend/dummy-data/`에 repeatable 마이그레이션(`R__*.sql`)으로 둔다. dummy 프로필의 `spring.flyway.locations`만 이 폴더를 더한다. 스키마는 운영과 같은 `db/migration`을 쓴다. 다시 적용돼도 안전하게 `INSERT ... ON DUPLICATE KEY UPDATE`로 쓴다.
- **패키지**: `dummy-data/`는 `src/main/resources` 밖에 두어 jar와 Docker 이미지에 들어가지 않는다.
- **코드**: 운영 코드(`src/main/java`)는 더미를 알지 않는다. 배치 같은 동작은 프로필 이름이 아니라 설정값(`etf.batch.enabled`)으로 켜고 끈다.
- **유지**: 화면이나 API가 새 ETF 값을 읽게 되면 같은 PR에서 `dummy-data/`에도 그 값을 채운다. 배치가 만드는 값(위험 수준, 임베딩, 현재 시세, `publish_state` 등)도 더미 데이터가 직접 넣는다. `dummy` 프로필은 배치를 끄므로, 더미 데이터가 비어 있으면 더미 DB에서 그 화면을 확인할 수 없고 스크린샷도 찍을 수 없다.
- 손으로 지어 쓴 더미 데이터 SQL은 [ADR 0029](0029-no-db-dump-restore.md)가 금지한 DB 덤프 복원이 아니다. 실제 데이터를 뜬 상태가 아니고, 실제 KRX·ETFro 값과 실제 종목명·종목코드를 담지 않으며, 리뷰를 거쳐 Git에서 관리한다.

## 검토한 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| **별도 더미 DB + dummy 프로필 + `dummy-data/` R__ 마이그레이션 (채택)** | 운영 DB·jar·코드에 더미가 섞이지 않는다. 스키마가 운영과 항상 같다. 파일을 고치면 다시 적용된다 | 더미 DB를 하나 더 띄운다. 직접 설치한 MySQL은 처음 한 번 root로 DB와 권한을 만든다 |
| 같은 `etf` DB에 더미 데이터를 넣는다 | DB가 하나라 준비가 쉽다 | 배치를 붙이면 실제 데이터와 섞인다. 더미만 지우기 어렵다 |
| `src/main/resources/db/migration`에 V 마이그레이션으로 넣는다 | 설정이 필요 없다 | 운영 jar와 운영 DB에 그대로 들어간다. 스키마 버전 번호와 부딪친다 |
| 서버 시작 때 코드로 넣는다(`@Profile("dummy")` 로더) | SQL 없이 자바로 만든다 | 운영 코드가 더미를 안다. 데이터가 jar에 들어간다 |

## 결과

- 로컬 실행은 `local`(운영과 같은 `etf`)과 `dummy`(더미 DB) 두 가지가 된다. 배치를 만들면 스케줄러는 `@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)`로 등록한다.
- 더미 데이터는 `backend/dummy-data/`의 `R__*.sql`에만 쓴다. 파일 이름의 설명 순서대로 적용되며, 모든 V 마이그레이션 뒤에 돈다.
- 더미 DB를 지워도(볼륨 `mysql-dummy-data` 삭제 또는 `DROP DATABASE etf_dummy`) `etf`는 그대로다. 단 `docker compose down -v`는 프로젝트의 볼륨을 모두 지우므로 더미 DB만 지울 때 쓰지 않는다([로컬 DB 구축](../conventions/local-db.md) 10절).

## 다시 검토할 조건

- 배치로 실제 데이터를 적재해도 더미 DB와 `dummy` 프로필은 없애지 않는다. 스크린샷은 계속 더미 DB 화면에서만 찍는다. 데이터 제공처가 외부 게시를 허용하면 그때 다시 정한다.
- 더미 데이터가 커져 마이그레이션 시간이 서버 시작을 눈에 띄게 늦추면 넣는 방식을 다시 정한다.

## 변경 이력

- 2026-12-08: 작성
- 2026-12-12: 더미 DB와 `dummy` 프로필을 한 묶음으로 정리하고 목적(화면 선행 개발, 가짜 데이터만, 스크린샷)을 적었다. 이전: 배치가 생기면 `dummy` 프로필과 `dummy-data/`를 없앨지 정한다
- 2026-12-12: 더미 데이터 유지 규칙을 더했다(새 ETF 값을 읽는 화면·API와 같은 PR에서 더미 데이터를 채운다)
