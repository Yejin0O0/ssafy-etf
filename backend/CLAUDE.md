# backend

Spring Boot 4 + Java 25 + MyBatis + MySQL BE다. 규칙 원본은 [BE 컨벤션](../docs/conventions/backend.md)이고, 이 파일은 요약이다.

## 명령 (`backend/`에서, Windows는 `.\mvnw.cmd`)

| 작업 | 명령 |
| --- | --- |
| 서버 실행 | `./mvnw spring-boot:run` (먼저 [로컬 DB 구축](../docs/conventions/local-db.md)) |
| 테스트 | `./mvnw test` (클래스 하나: `-Dtest=클래스명`) |
| 형식 자동 수정 | `./mvnw spotless:apply` |
| 전체 검사 (CI와 같다) | `./mvnw verify` — 형식, Checkstyle, SpotBugs, 테스트(ArchUnit 포함), JaCoCo |
| API 명세 | 서버 실행 후 `/swagger-ui.html`, JSON은 `/v3/api-docs` |

작업을 마치기 전에 `spotless:apply`와 `verify`를 실행한다.

## 패키지 (컨벤션 3번)

- 루트는 `com.ssafy.etf`. 도메인 패키지(`auth`, `member`, `etf`, `recommendation`, `interestetf`, `riskprofile`, `evaluation`, `datacollect`, `updates`)에 Controller·Service·Repository·DTO를 함께 둔다. 공통 설정·예외는 `global`.
- 도메인 패키지는 그 기능을 처음 만들 때 만든다. 빈 패키지를 미리 만들지 않는다.
- 요청 DTO는 `Request`, 응답 DTO는 `Response`로 끝낸다. 도메인끼리 같은 이름의 DTO를 두지 않는다.
- 테이블은 Flyway 마이그레이션(`src/main/resources/db/migration/`), SQL은 Mapper XML(`src/main/resources/mapper/`)에만 쓴다.

## 꼭 지킬 것

- Controller에서 Repository·Mapper를 직접 호출하지 않는다. 도메인 간 Service 순환 의존을 만들지 않는다. (`ArchitectureTest`가 막는다)
- 오류는 `BusinessException`을 상속한 예외로 던지고, 응답은 `GlobalExceptionHandler`가 RFC 9457 형식으로 만든다([API 규약](../docs/conventions/api.md) 6·7절). 새 오류 코드는 API 규약 표와 FE `errorMessages.ts`에 함께 추가한다.
- 비밀번호, 토큰 등 민감정보와 요청 본문 전체를 로그에 남기지 않는다.
- 시크릿은 `backend/.env`로만 다룬다. `.env`는 커밋하지 않고, 변수 이름은 `.env.example`에 적는다.
- 금액과 비율은 `BigDecimal`. 결측값은 `null`로 둔다(0이나 빈 문자열로 바꾸지 않는다).
