# BE 컨벤션

> 원본: 노션 「BE」 (2026-12-03 내보내기에서 이전)

> 핵심 규칙 요약은 `backend/CLAUDE.md`에 둔다. 이 문서를 복사하지 않고 20~30줄 요약과 이 문서 링크만 담는다: 실행·테스트·검사 명령, 도메인 패키지 규칙(3번), 꼭 지킬 것(Controller에서 Repository 직접 호출 금지, 비밀번호·토큰 등 민감정보 로그 금지, 시크릿은 `.env`로만). 파일은 BE 프로젝트를 만들 때 함께 만든다.

## 1. 스택·명령어

- 언어 : Java 25
- 프레임워크 : Spring Boot 4.1.2
- 빌드 도구 : Maven
- API 문서 : springdoc-openapi 3.x (`springdoc-openapi-starter-webmvc-ui`). Spring Boot 4에는 3.x만 맞는다. 2.x 이하를 쓰면 `/swagger-ui.html`과 `/v3/api-docs`가 404가 된다. 명세 작성 기준은 공통 API 규약 8번을 따른다.

### 실행 명령

`backend/`에서 Maven Wrapper가 설정된 경우 아래 명령을 사용한다.

| 작업 | macOS / Linux | Windows PowerShell |
| --- | --- | --- |
| 서버 실행 | `./mvnw spring-boot:run` | `.\mvnw.cmd spring-boot:run` |
| 테스트 | `./mvnw test` | `.\mvnw.cmd test` |
| 빌드 | `./mvnw package` | `.\mvnw.cmd package` |
| 빌드 결과 정리 | `./mvnw clean` | `.\mvnw.cmd clean` |
| 검증 | `./mvnw verify` | `.\mvnw.cmd verify` |
| 형식 자동 수정 | `./mvnw spotless:apply` | `.\mvnw.cmd spotless:apply` |

- 실제 프로젝트의 Maven Wrapper와 Spring Boot Maven 플러그인 설정을 확인한다.
- `verify`는 형식 검사(`spotless:check`), Checkstyle, SpotBugs, 테스트(ArchUnit 포함), JaCoCo 리포트를 한 번에 실행한다. 도구 구성은 2절을 따른다.
- 로컬 실행에 필요한 환경변수를 먼저 설정한다.

## 2. 코드 스타일

- Java 코드 스타일은 [캠퍼스 핵데이 Java 코딩 컨벤션 v1.2.0](https://naver.github.io/hackday-conventions-java/)을 따른다.
  - Github : <https://github.com/naver/hackday-conventions-java>
- 포매터·검사 설정 : `backend/config/`에 핵데이 [rule-config](https://github.com/naver/hackday-conventions-java/tree/master/rule-config) 파일을 복사해 커밋한다. 네트워크 URL로 참조하지 않는다.
- 검사 명령 : `verify` (1절 실행 명령). 형식은 `spotless:apply`로 고친다.
- 팀 예외 : 없음. 생기면 규칙과 변경 내용을 여기에 적는다.

### 코드 품질 도구

> 원본: 노션 「코드 품질 관리 도구」. 버전은 2026-12-04 기준 최신이며, 모두 Java 25를 지원하는 버전이다.

| 역할 | 도구·버전 | 설정 | 실패 기준 |
| --- | --- | --- | --- |
| 포매터 | Spotless Maven 플러그인 3.12.0 (Eclipse 엔진) | `naver-eclipse-formatter.xml`, import 순서는 `naver.importorder` | `spotless:check`에서 형식이 어긋나면 실패 |
| IDE 포매터 | IntelliJ | `naver-intellij-formatter.xml` | 없음 (저장 시 형식 맞춤용) |
| 린터 | maven-checkstyle-plugin 3.6.0 + Checkstyle 14.5.0 | `naver-checkstyle-rules.xml`, `naver-checkstyle-suppressions.xml` | 위반 1건이라도 있으면 실패 |
| 버그 탐지 | spotbugs-maven-plugin 4.10.5.0 | 기본 규칙, 제외는 `spotbugs-exclude.xml` | 처음부터 High 등급 경고가 있으면 실패 |
| 커버리지 | jacoco-maven-plugin 0.8.16 | 리포트만 생성 | 목표치를 강제하지 않는다 |
| 구조 규칙 | ArchUnit 1.5.1 (`archunit-junit6`, Spring Boot 4는 JUnit 6) | 테스트 코드로 작성 | 테스트 실패 = 빌드 실패 |

- ArchUnit으로 5절의 규칙을 강제한다: Controller에서 Repository 직접 호출 금지, 도메인 간 Service 순환 의존 금지.
- SpotBugs 경고는 그냥 두지 않는다. 쌓이면 진짜 문제가 묻힌다.
  - 먼저 코드를 확인하고, 진짜 문제면 고친다.
  - 여러 곳에서 반복되는 오탐 규칙은 `backend/config/spotbugs-exclude.xml`에 왜 껐는지 주석과 함께 제외한다. 예: Spring 생성자 주입과 DTO·record 필드 반환에 걸리는 `EI_EXPOSE_REP`, `EI_EXPOSE_REP2`. 미리 끄지 않고 실제로 경고가 나오면 추가한다.
  - 한 곳에서만 나는 오탐은 `@SuppressFBWarnings`에 `justification`(이유)을 적는다. `spotbugs-annotations` 의존성이 필요하다.
  - 제외 파일에 규칙을 추가하는 것도 PR 리뷰 대상이다.
- PMD와 SonarQube는 쓰지 않는다. SpotBugs와 겹치고 SonarQube는 서버 운영이 필요하다.
- `google-java-format`을 쓰지 않는다. 핵데이는 하드탭을 쓰므로 충돌한다.
- 실행 환경: 로컬에서 커밋 전 `spotless:apply`, PR마다 CI에서 `verify`를 돌리고 실패하면 병합하지 않는다.

### 버전을 바꿀 때 확인할 것

2026-12-07 BE 프로젝트를 만들며 아래를 확인했고 `verify`가 통과했다. 도구 버전을 바꿀 때 다시 확인한다.

- maven-checkstyle-plugin에 들어 있는 Checkstyle은 오래된 버전이다. 플러그인 `<dependencies>`에 `com.puppycrawl.tools:checkstyle:14.5.0`을 직접 지정해야 Java 25 문법을 해석한다.
- Spotless 3.12.0의 Eclipse 포매터와 Checkstyle 14.5.0은 Java 25 새 문법(`import module`, compact source file, 생성자 본문의 `super()` 앞 문장, 이름 없는 변수 `_`)을 처리한다. 해당 문법이 든 파일로 `spotless:apply`·`spotless:check`·`checkstyle:check`를 돌려 확인했다.
- SpotBugs는 4.9.3 이하에서 Java 25 클래스 파일을 분석하지 못한다. 4.10.x 이상을 쓴다.
- 설정을 적용하고 `verify`가 통과하는 것을 확인하기 전에는 도입 완료로 보지 않는다.

## 3. 패키지 구조

- 루트 패키지는 `com.ssafy.etf`다. 도메인 패키지는 그 아래에 둔다(`com.ssafy.etf.auth`).
- 패키지는 서비스의 도메인을 기준으로 나눈다. 도메인 목록은 아래 표이고, FE `features/` 폴더도 같은 목록을 쓴다.

| 도메인 | BE 패키지 | FE 폴더 | 담는 기능 |
| --- | --- | --- | --- |
| 인증 | `auth` | `auth` | 로그인·가입·토큰·카카오 (MVP-A01~A04) |
| 회원 | `member` | `member` | 내 정보·탈퇴·비밀번호 변경 (MVP-A05·A06·A09), 회원 페이지·팔로우·팔로워·팔로잉 목록 (MVP-C17~C19) |
| ETF | `etf` | `etf` | 목록·검색·상세 (MVP-L01·L02·L08, MVP-S, MVP-D01~D07), 홈 캐러셀 (MVP-H02) |
| 추천 | `recommendation` | `recommendation` | 추천 점수·AI 추천 카드·임베딩 (MVP-L03~L06·L09) |
| 관심 ETF | `interestetf` | `interest-etf` | MVP-W01~W04 |
| 투자성향 테스트 | `riskprofile` | `risk-profile` | MVP-T01~T12 (용어집 `riskProfile`) |
| ETF 평가 | `evaluation` | `evaluation` | MVP-D08·D09 |
| 커뮤니티 | `community` | `community` | 게시글·댓글·작성자 캐릭터 (MVP-C01~C10), 회원 페이지 글 목록·팔로잉 탭 (MVP-C17·C20의 글 목록) |
| 데이터 수집 | `datacollect` | (없음) | KRX·ETFro 수집 배치, 분류 계산 |
| ETF 소식 | `updates` | `updates` | 소식 수집·해설 배치, 소식 조회 (UPD-01~07) |
| 공통 | `global` | `shared` | 설정·예외·API 클라이언트 |

- Java 패키지 이름에는 하이픈을 쓸 수 없어 BE는 붙여 쓰고, FE 폴더는 케밥 표기를 쓴다.
- 새 도메인이 필요하면 이 표에 먼저 추가한다.
- 커뮤니티가 다른 도메인을 읽는 방법:
  - 글을 저장할 때(MVP-C03·C04) ETF 태그가 지금 고를 수 있는 ETF인지는 `etf` 도메인이 제공하는 확인 메서드로 판단한다. 없는 종목코드·상장폐지 판단을 검색·관심 ETF와 한곳에서 쓴다. 고를 수 없으면 `INVALID_INPUT`과 `errors[].code` `ETF_NOT_SELECTABLE`이다([API 규약](api.md)).
  - 목록·상세를 보여줄 때(MVP-C01·C02·C06·C10)는 글·작성자 닉네임·작성자의 현재 유형(`risk_profile_result`)·ETF 태그의 상장 상태를 한 번의 조회(JOIN)로 읽는다. 단순 조회라 다른 도메인 테이블을 직접 읽는다(5절). 한 응답을 한 번에 읽으므로 같은 작성자가 여러 번 나와도 캐릭터와 태그 상태가 같다.
  - FE는 ETF 태그 선택에 `@/features/etf`의 검색 부품을 쓰고, 작성자 캐릭터는 결과 화면과 같은 8유형 그림을 쓴다.
- 팔로우는 새 도메인을 만들지 않고 `member`에 둔다. 회원 페이지 상단, 팔로우·언팔로우, 팔로워·팔로잉 목록이 여기에 속한다. 회원 페이지의 글 목록과 커뮤니티 팔로잉 탭은 게시글 목록이라 `community`에 두고, 팔로우 관계는 `follow` 테이블을 직접 조인해 읽는다(5절).
- 아래 구조 예시의 `member`, `order`는 배치 방식을 보여 주는 예시다.
- 도메인과 관련된 Controller, Service, Repository, DTO는 해당 도메인 패키지에 둔다.
- 여러 도메인에서 사용하는 설정과 공통 예외 처리는 `global` 패키지에 둔다.
- 아래 구조는 선택지다. 처음에는 A안을 적용하고, 도메인 내부의 파일이 많아져 관리하기 어려워지면 B안으로 세분화하는 것을 고려한다.

### 필수 : 도메인 안에 파일을 함께 배치

- 도메인 내부를 계층별 하위 패키지로 나누지 않아 관련 파일을 한곳에서 찾기 쉽다.

```text
com.example
├── member/
│   ├── Member.java
│   ├── MemberController.java
│   ├── MemberService.java
│   ├── MemberRepository.java
│   ├── MemberRequest.java
│   └── MemberResponse.java
├── order/
│   ├── Order.java
│   ├── OrderController.java
│   ├── OrderService.java
│   └── OrderRepository.java
└── global/
    ├── config/
    └── exception/
```

### 선택 : 도메인 안을 계층별로 세분화

- 도메인 내부의 파일이 많아지면 필요한 하위 패키지를 만들어 역할별로 나눈다.

```text
com.example
├── member/
│   ├── controller/
│   ├── service/
│   ├── repository/
│   ├── domain/
│   └── dto/
├── order/
│   ├── controller/
│   ├── service/
│   ├── repository/
│   ├── domain/
│   └── dto/
└── global/
    ├── config/
    └── exception/
```

## 4. 네이밍

- Java 기본 네이밍은 [캠퍼스 핵데이 Java 코딩 컨벤션 v1.2.0](https://naver.github.io/hackday-conventions-java/)을 따른다.
- 프로젝트에서 사용하는 접미사와 약어는 아래에 명시한다.
  - 요청 DTO는 `Request`, 응답 DTO는 `Response`로 끝낸다. (`InterestEtfAddRequest`, `EtfDetailResponse`) springdoc은 DTO 클래스 이름을 명세의 스키마 이름으로 쓰고, FE 타입 이름도 여기서 생성된다.
  - 서로 다른 도메인에 같은 이름의 DTO를 두지 않는다. 스키마 이름이 겹치면 명세에서 하나가 덮어써진다.

## 5. 계층별 책임

| 계층 | 주요 책임 | 제한 사항 |
| --- | --- | --- |
| Controller | HTTP 요청·응답과 입력값 검증을 담당한다. | 비즈니스 로직과 DB 접근을 직접 처리하지 않는다. |
| Service | 유스케이스와 트랜잭션 경계를 담당한다. | HTTP 요청·응답 형식에 의존하지 않는다. |
| Repository | 데이터 조회·저장을 담당한다. | 비즈니스 흐름을 판단하거나 HTTP 응답을 생성하지 않는다. |
| Domain | 도메인 데이터와 핵심 규칙을 담당한다. | Controller나 HTTP 요청·응답에 의존하지 않는다. |
| DTO | 필요한 데이터를 전달한다. | 비즈니스 흐름이나 DB 접근을 담당하지 않는다. |

- Controller에서 Repository를 직접 호출하지 않는다.
- 데이터 변경을 처리하는 Service 메서드에 `@Transactional`을 적용한다. 여러 변경이 하나의 작업이라면 함께 성공하거나 실패하도록 같은 트랜잭션에서 처리한다.
- 다른 도메인의 데이터를 변경하거나 해당 도메인의 비즈니스 규칙이 필요한 경우, 해당 도메인이 제공하는 Service를 통해 처리한다. **단순 조회는 필요에 따라 Repository를 직접 참조**할 수 있다.
  - 도메인 간 Service가 서로를 참조하는 순환 의존이 생기지 않도록 한다.

### 데이터 검증

| 검증 종류 | 예시 | 주로 담당하는 곳 |
| --- | --- | --- |
| **요청 형식·값** | 필수값 누락, 문자열 길이, 이메일 형식 | Controller에서 요청 DTO를 검증 |
| **업무 처리 조건** | 이미 가입된 이메일인지, 주문 가능한 회원인지 | Service |
| **도메인 자체의 규칙** | 주문 수량은 1 이상, 잔액은 음수가 될 수 없음 | Domain 객체 |
| **데이터 무결성** | 이메일 중복 방지, 필수 컬럼 | DB 제약 조건 |

- Spring에서는 보통 요청 DTO에 검증 조건을 선언하고 Controller에서 `@Valid`로 실행함. Service의 중복 확인은 이해하기 쉬운 오류를 반환하는 데 도움이 되지만, 동시 요청까지 고려하면 DB 제약도 필요
- ex) 회원 가입의 경우,
    1. **요청 DTO**에서 이메일이 비어 있지 않고 형식이 맞는지 확인합니다.
    2. **Service**에서 이미 가입된 이메일인지 확인하고 가입 절차를 진행합니다.
    3. **Domain**에서 회원 객체가 항상 지켜야 하는 규칙을 보장합니다.
    4. **DB**의 유니크 제약으로 동시에 같은 이메일이 가입되는 상황까지 막습니다.

### MyBatis Mapper SQL 작성

- MyBatis Mapper에서 사용하는 SQL은 모두 Mapper XML에 작성한다. Java Mapper 인터페이스에는 메서드를 선언하고 SQL 어노테이션으로 쿼리를 작성하지 않는다.
- 대량 적재 쿼리의 실행 방식과 처리 단위는 실제 데이터 수집 배치를 개발할 때 정한다. Mapper 테스트 도구는 8절을 따른다.

### 동시성

- 회원당 한도가 있는 변경(관심 ETF 30개, MVP-W01)은 같은 트랜잭션에서 회원 행을 `SELECT ... FOR UPDATE`로 잠근 뒤 최신 개수를 확인하고 추가한다. 잠금은 트랜잭션이 끝나면 풀린다. 서로 다른 회원은 잠금을 공유하지 않는다.
- 개수 조회가 최신 커밋 상태를 보도록 트랜잭션 격리 수준과 조회 방식을 구현할 때 테스트로 검증한다(29개 상태에서 서로 다른 ETF 동시 등록 시 하나만 성공).
- 회원당 한 건만 허용하는 데이터(관심 ETF, ETF 평가)는 `(회원 ID, ETF 코드)` 유니크 제약으로도 막는다. 동작 규칙은 요구사항 [MVP-W01·W02 공통](../requirements/interest-etf.md), [MVP-D08 보충](../requirements/etf-detail.md)을 따른다.

## 6. 예외 처리

- 업무 규칙을 만족하지 못하면, 발생한 문제를 예외 이름이나 오류 코드로 구분할 수 있도록 한다.

    ```java
    # 예외 이름과 위치는 해당 도메인에 맞게 결정
    # ex) 회원을 조회했는데 해당 회원이 없을 때:
    
    throw new RuntimeException("오류 발생"); ( X )
    throw new MemberNotFoundException(); ( O )
    ```

- MVC 요청 처리 중 발생한 예외는 `@RestControllerAdvice`의 `@ExceptionHandler`에서 처리한다.
- 핸들러는 예외를 상황에 맞는 HTTP 상태 코드와 공통 오류 응답으로 변환한다.
  - 오류 응답 형식과 오류 코드 체계는 [API 규약](api.md)을 따른다.
- **요청값 검증**에 실패하면, 클라이언트가 수정할 수 있도록 검증 오류 정보도 공통 오류 응답 형식에 맞춰 반환한다. ( 검증 오류 정보 - 클라이언트가 무엇을 고쳐야 하는지 알 수 있도록 전달하는 내용 )
- 예상하지 못한 서버 오류는 서버에 기록하고, 클라이언트에는 내부 구현 정보나 스택 트레이스를 노출하지 않는다.
- 예외를 처리하지 않고 무시하거나, 모든 예외를 같은 상태 코드로 변환하지 않는다.
- 인증·인가나 필터 단계에서 발생한 오류는 MVC 전역 핸들러의 처리 범위 밖일 수 있으므로 해당 보안·필터 설정에서 별도로 처리한다.

| 오류가 발생한 곳 | 일반적인 처리 |
| --- | --- |
| **Controller** | 요청값 검증 실패 등의 예외를 전역 핸들러로 전파 → `400` 등으로 변환 |
| **Service** | 업무 조건을 만족하지 못하면 상황에 맞는 예외를 발생 → 전역 핸들러가 `404`, `409` 등으로 변환. Service에서 복구할 수 있다면 직접 처리 |
| **Repository** | 조회 결과가 없는 경우와 DB 오류를 구분. 처리하지 못한 DB 예외는 전파 → 전역 핸들러가 안전한 응답으로 변환 |

## 7. 로깅

- 예상 가능한 요청 실패를 모두 ERROR로 기록하지 않는다.
- 예상하지 못한 서버 오류는 전역 예외 핸들러에서 원인과 함께 기록한다.
- 같은 예외를 여러 계층에서 중복 기록하지 않는다.
- **비밀번호, 토큰 등 민감정보와 요청 본문 전체를 로그에 기록하지 않는다.**

### 로그 레벨 기준

| 레벨 | 기록 기준 | 예시 |
| --- | --- | --- |
| **ERROR** | 정상 처리하지 못한 예상 밖의 서버 오류 | DB 연결 실패, 처리되지 않은 예외 |
| **WARN** | 처리는 이어지지만 확인이 필요한 상황 | 외부 API 재시도 |
| **INFO** | 운영에서 확인할 주요 이벤트 | 서버 시작, 중요한 작업 완료 |
| **DEBUG** | 문제 분석에 필요한 상세 처리 정보 | 처리 과정의 분기 및 상태 |
| **TRACE** | 더욱 상세한 실행 흐름 | 필요할 때 제한적으로 사용 |

### 추후 확장 고려

현재 필수 적용 규칙은 아니다. MVP에서는 요청별 추적 + MDC만 필요해지면 도입하고, 나머지는 하지 않는다. 서버가 한 대이고 시연용 서비스라 `docker logs`로 충분하다.

| 확장 항목 | MVP | 필요한 상황과 고려할 내용 |
| --- | --- | --- |
| 요청별 추적 | 필요하면 도입 | 동시 요청의 로그를 구분하기 어려워지면 request ID를 부여해 같은 요청의 로그를 연결한다. 응답 헤더는 `X-Request-Id`다([API 규약](api.md) 10절). MDC와 함께 도입한다. |
| MDC | 필요하면 도입 | 요청별 공통 정보(request ID)를 로그에 자동으로 포함한다. 요청 종료 시 값을 정리하고 비동기 작업에는 컨텍스트 전파를 별도로 고려한다. |
| 로그 수집·검색 | 하지 않음 | 서버가 여러 대이거나 재시작 후에도 로그를 살펴봐야 하면 중앙 수집과 검색을 도입한다. |
| 구조화된 로그 | 하지 않음 | 로그 검색·집계를 자동화할 필요가 생기면 일정한 필드나 JSON 형식으로 기록한다. |
| 서비스 간 추적 | 하지 않음 | 여러 서비스를 거치는 요청을 추적해야 하면 trace ID와 분산 추적 도구를 검토한다. |
| 모니터링·알림 | 하지 않음 | 장애를 빠르게 발견해야 하면 오류율 등에 대한 대시보드와 알림을 설정한다. |

## 8. 테스트

- 핵심 업무 규칙의 정상 상황과 중요한 실패 상황을 테스트한다.
- 버그를 수정할 때는 가능하면 문제를 재현하는 테스트를 추가한다.
- 단위 테스트는 개별 기능을 분리해 검증하고, 통합 테스트는 여러 구성 요소의 연결을 검증한다.
- 테스트는 실행 순서에 의존하지 않게 작성하고, 운영 DB와 실제 사용자 데이터를 사용하지 않는다.
- 테스트 파일은 대상 코드와 같은 패키지 경로에 두고, 클래스 이름은 `Test`로 끝낸다.
- 테스트 메서드 이름은 영문 camelCase로 쓰고, 무엇을 확인하는지는 `@DisplayName`에 한국어로 적는다. 한글 메서드 이름은 Checkstyle(`MethodName`)이 막는다.
- 작업을 마치기 전에 관련 테스트를 실행한다.
- 테스트 도구 : `spring-boot-starter-test`(JUnit 6, AssertJ, Mockito)와 `spring-boot-starter-webmvc-test`(`@WebMvcTest`). Spring Boot 4부터 `@WebMvcTest`는 별도 스타터에 있다.
  - Service·Domain은 스프링 없이 단위 테스트하고, 의존 객체는 Mockito로 대신한다.
  - Controller는 `@WebMvcTest`로 웹 계층만 띄워 검증 실패(400), 오류 응답 형식, 인증 필요 여부를 확인한다. Mock 빈은 `@MockitoBean`을 쓴다(`@MockBean`은 Boot 4에서 제거됨).
  - 인증 기능을 만들 때 `spring-boot-starter-security-test`를 추가한다.
  - DB 테스트: 필요해지면(SQL이 복잡해질 때) Testcontainers MySQL과 `@MybatisTest`를 도입한다. H2는 쓰지 않는다. 그 전에는 Service 테스트에서 Mapper를 Mockito로 대신한다.
  - 외부 API(KRX, ETFro, AI)는 테스트에서 실제로 호출하지 않는다.
- 테스트 실행 명령 : `.\mvnw.cmd test` (macOS·Linux는 `./mvnw test`). 클래스 하나만 돌릴 때는 `-Dtest=클래스명`을 붙인다.

## 9. 설정·시크릿

- 로컬 개발에 필요한 API 키, DB 비밀번호 등 시크릿은 `backend/.env` 파일로 관리한다.
- 로컬 DB의 데이터베이스·계정 이름(팀 공통값)과 준비 순서는 [로컬 DB 구축](local-db.md)을 따른다.
- `.env`는 `.gitignore`에 추가하고 실제 시크릿을 코드나 Git 저장소에 올리지 않는다.
- 필요한 변수 이름과 설정 방법은 실제 값 없이 `backend/.env.example`에 작성해 공유한다.
- 로컬·운영 환경의 설정을 구분하며, 운영 시에는 배포 환경의 환경변수나 시크릿 관리 기능으로 주입한다.
- Spring Boot는 `.env`를 기본으로 자동 로드하지 않는다. 로컬은 `application-local.yml`에 아래 한 줄을 두어 `.env`를 설정 파일로 읽는다. 별도 라이브러리를 쓰지 않고, `mvnw`와 IDE 실행에서 똑같이 동작한다.

```yaml
# application-local.yml
spring:
  config:
    import: optional:file:.env[.properties]
```

- `.env`의 `DB_PASSWORD=...`는 설정값이 되어 `${DB_PASSWORD}`로 쓴다. `optional:`이라 `.env`가 없는 환경(운영)에서는 무시되고 환경변수를 쓴다.
- `.env`는 `backend/`에서 실행한다는 전제의 상대 경로다. IDE 실행 설정의 작업 폴더도 `backend/`로 둔다.
- 프로필은 `local`(개발자 PC), `dummy`(개발자 PC, 더미 DB), `prod`(배포 서버) 세 가지다. 공통 설정은 `application.yml`, 환경별 설정은 `application-local.yml`, `application-dummy.yml`, `application-prod.yml`에 둔다.
- `dummy`는 운영 DB(`etf`)와 떨어진 더미 DB(`etf_dummy`)에 붙고, 운영과 같은 마이그레이션에 `backend/dummy-data/`의 더미 데이터(`R__*.sql`)를 더한다. `SPRING_PROFILES_ACTIVE=dummy`로 켠다([ADR 0031](../adr/0031-separate-dummy-db.md), [로컬 DB 구축](local-db.md) 10절).
- 운영 코드(`src/main/java`)는 더미를 알지 않는다. `@Profile("!dummy")`처럼 프로필 이름으로 동작을 바꾸지 않고, 설정값으로 켜고 끈다. 배치 스케줄러는 `@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)`로 등록하고, `application-dummy.yml`이 `etf.batch.enabled: false`로 끈다. `application-local.yml`은 `${ETF_BATCH_ENABLED:false}`로 기본을 끄고, 시연처럼 자동 실행이 필요할 때만 `.env`에서 켠다([배치 설계](../design/data-pipeline.md#실행-방식과-일상-수집) 실행 방식). prod는 설정이 없어 켜진다.
- 기본 프로필은 `local`이다. `application.yml`에 아래를 두어, 프로필을 지정하지 않고 실행하면(`mvnw`, IDE 모두) local로 켜진다. 팀원이 따로 설정하지 않는다.
- 배포 서버는 Docker Compose 환경변수 `SPRING_PROFILES_ACTIVE=prod`로 prod를 켠다. 이 값을 빠뜨리면 local로 켜지지만, 서버에는 `.env`가 없어 DB 연결에 실패하므로 바로 드러난다.

```yaml
# application.yml
spring:
  profiles:
    default: local
```

```text
# backend/.env.example — 실제 값 없이 공유
DB_PASSWORD=
EXTERNAL_API_KEY=

# backend/.env — 각자 작성하고 ignore
DB_PASSWORD=실제_비밀번호
EXTERNAL_API_KEY=실제_API_키
```

## 10. 문서화

- 코드만으로 이해하기 어려운 사용법이나 주의사항은 주석 또는 Javadoc으로 설명한다.
- 코드 변경 시 관련 주석과 문서도 함께 갱신한다.
- API 요청·응답이나 오류 코드가 변경되면 공통 API 명세를 갱신한다.
