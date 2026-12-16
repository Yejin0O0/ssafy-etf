# 시스템 아키텍처

> 원본: 노션 「시스템 설계 · ERD · API」 (2026-12-03 내보내기에서 이전)

> 배포 방식은 [0007 배포 구성](../adr/0007-single-server-docker-compose.md), 데이터 수집 배치는 [data-pipeline.md](data-pipeline.md)를 따른다.

## 구성도

```mermaid
flowchart LR
  FE["사용자 브라우저<br/>Vue 3 · Pinia · TanStack Query"] -->|"HTTP (시연) / HTTPS (서버)"| NGINX["Nginx<br/>정적 파일 · /api 프록시"]
  NGINX -->|REST JSON| API
  subgraph SB["Spring Boot (단일 애플리케이션)"]
    API["API"]
    BATCH["수집 배치<br/>@Scheduled"]
  end
  API -->|MyBatis| DB[(MySQL)]
  BATCH -->|저장| DB
  BATCH -->|매일 수집| EXT["외부 데이터 공급자<br/>KRX · ETFro"]
  BATCH -->|임베딩 생성| GMS["SSAFY GMS<br/>임베딩 모델"]
  BATCH -.->|대조용| PUB["공공데이터포털"]
  API -->|OAuth 로그인| KAKAO["카카오 로그인"]
  API -->|ETF BOT 답변·SSE| LLM["SSAFY GMS<br/>gpt-4o-mini"]
  API -.->|추후 도입| REDIS[("Redis<br/>Refresh 토큰 · 캐시")]
```

**원칙**: 외부 API → 백엔드 → DB → 프론트엔드. FE는 외부 API를 직접 호출하지 않으며, 외부 API 인증정보는 서버에서만 관리합니다.

- FE ↔ BE: REST JSON, `/api/v1` 경로로 통신. 세부 규칙은 [API 규약](../conventions/api.md) 참고
- 인증: JWT + 카카오 로그인. 세부 내용은 [인증 및 보안 설계](auth.md) 참고

## 기술 구성

| 영역 | 선택 | 상태 |
| --- | --- | --- |
| FE | Vue 3 + Pinia + TanStack Query | 확정 |
| BE | Spring Boot + MyBatis | 확정 |
| DB | MySQL | 확정 |
| 서버 구성 | Spring Boot 하나에 API와 수집 배치(@Scheduled)를 함께 둠. 배치 서버는 분리하지 않음 | 확정 |
| 웹 서버 | Nginx (배포 환경만). Vue 정적 파일 서빙, /api 프록시, HTTPS | 확정 |
| 인증 | JWT (Access 메모리 + Refresh HttpOnly 쿠키, Refresh는 DB 저장) + 카카오 로그인 (Spring Security OAuth2 Client) | 확정 |
| Redis | Refresh 토큰 저장·캐시 용도 | 추후 도입 |
| AI(LLM) | ETF BOT: SSAFY GMS `gpt-4o-mini`, Spring AI OpenAI 모듈 + SSE ([ADR 0037](../adr/0037-bot-llm-spring-ai-sse.md)). 추천 이유 문장(MVP-L07)은 미정(Next, [미결 목록](../../etf-docs-open-items.md#2-미결-목록) 2-4) | ETF BOT 확정 |
| 임베딩 | SSAFY GMS 경유 `text-embedding-3-small`. MySQL 저장 + 메모리에서 유사도 계산, 벡터 DB 없음 ([ADR 0024](../adr/0024-embedding-mysql-in-memory-gms.md)) | 확정 |
| 외부 데이터 공급자 | KRX Open API, ETFro, 공공데이터포털 (확장: 한국투자증권) | 비공개 시연에 한해 허용 |

> 데이터별 출처와 갱신 주기는 [데이터 정리본 v0.1](../data/sources.md) 을 기준으로 합니다.

## 실행·배포 환경

**로컬** : Vite 개발 서버(`/api`와 공유 HTML용 `/share/{code}` → proxy) → Spring Boot → MySQL(직접 설치 또는 docker compose, [로컬 DB 구축](../conventions/local-db.md)). 배치 없이 화면을 볼 때는 `dummy` 프로필로 더미 DB(`etf_dummy`, Docker는 3307)에 붙는다([ADR 0031](../adr/0031-separate-dummy-db.md))

**시연(노트북)** : Nginx(`http://localhost`, Vue 정적 파일, `/api`·`/share/{code}` 프록시) → Spring Boot(API + @Scheduled 배치) → MySQL

**서버로 옮긴 뒤** : 위 구성에 HTTPS·도메인·접근 제한을 더한다([서버 이전 체크리스트](server-migration.md))

- 개발 환경 연결은 **Vite 프록시**. FE API는 `/api` 상대 경로로 호출한다 (`localhost:8080` 직접 호출 시 쿠키가 붙지 않음). 공유 링크 `/share/{code}`도 BE로 전달하며, FE 공유 화면 `/test/shared/{code}`는 Vite가 제공한다. 시연·서버 모두 Nginx가 `/share/{code}`를 Spring Boot로 넘기고, 그 밖의 경로는 Vue `index.html`로 돌려준다. 서버로 옮길 때는 도메인만 바뀐다.
- Nginx는 `/api`를 넘길 때 `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`를 붙인다. 지표 이벤트 쓰기 한도(MVP-T11 보충)가 이 헤더의 마지막 주소로 요청자를 가른다. 헤더가 없으면 모든 요청이 Nginx 주소 하나로 묶여 한도를 함께 쓴다. Spring Boot 포트(8080)는 호스트에 열지 않고 Nginx만 붙는다. 사설 주소에서 바로 붙으면 헤더를 꾸며 한도를 피할 수 있다.
- 지표 이벤트의 90일 정리가 실행된 DB에서 이전 버전으로 롤백할 때는 전환 전에 이벤트 쓰기(`POST /api/v1/risk-profiles/events`)와 관리자 지표 조회(`GET /api/v1/admin/risk-profile-metrics`)를 차단한다. 쓰기는 보관 정책에 맞는 버전으로 복구한 뒤 재개한다. 이미 구버전으로 쓰기를 받았다면 해당 구간의 지표를 검증하고 필요한 데이터를 정정한다. 조회 기간 검사가 적용된 버전으로 복구하거나 조회에 필요한 데이터를 복원한 뒤, 집계가 올바른 것을 확인하고 조회를 재개한다.
  - 이벤트 쓰기가 차단된 시작·종료 시각을 기록한다. 차단 중 전송된 이벤트는 유실될 수 있고, 차단이 끝난 뒤 저장된 결과 도달과 짝이 맞지 않을 수 있다. 차단 구간이 포함된 지표와 차단 중 시작한 시도가 재개 후 결과에 반영될 수 있는 지표는 불완전하다고 운영 기록과 보고서에 표시한다. 유실 여부를 확인할 수 없는 완료율은 비교나 의사 결정에 사용하지 않는다.
- 수집 코드는 `datacollect` 패키지에 모아 필요해지면 별도 애플리케이션으로 분리할 수 있게 둔다. 임베딩 코드는 `recommendation`에 두고 데이터 수집 작업에서 호출하며 내부 구성은 개발 시 정한다
- 개발 중에는 수동 갱신 API를 사용하고 시연 중에는 설정으로 자동 배치를 켠다. 수동·자동 배치 시작 시 KRX 누락분을 확인한다([데이터 수집 배치](data-pipeline.md)). 서버 시작만으로 수집하지 않는다.
- 단일 인스턴스에서 수동·자동 배치는 공통 원자적 실행 잠금으로 중복을 막는다. 서버를 여러 대로 늘리면 인스턴스 간 잠금이 필요하다.
- ngrok은 본 배포가 아니라 개발 중 공유·외부 콜백 테스트용 보조 도구로만 사용
- 시연은 노트북에서 Nginx를 거쳐 `http://localhost`로 한다. CI(GitHub Actions)는 지금 붙이고, 서버·도메인·HTTPS·CD는 서버로 옮길 때 정한다 ([ADR 0007](../adr/0007-single-server-docker-compose.md), [서버 이전 체크리스트](server-migration.md))
- 환경마다 다른 주소(카카오 리다이렉트, FE 주소)는 코드에 넣지 않고 환경변수로 둔다
- 환경 분리(local / dummy / prod 프로필)는 [BE 컨벤션](../conventions/backend.md) 9절에서 정했다. dummy는 개발자 PC에서 더미 DB를 쓰는 프로필이고 배치를 켜지 않는다

**정한 것**

- 시연 서버 접근 제한과 비밀 값 관리는 [인증 및 보안 설계](auth.md) 의 '06. 보안 운영'에서 다룬다
- [x]  시연 서버 주소 고정: 노트북 시연이라 `http://localhost`로 고정된다. 카카오에 이 주소를 등록한다. 서버로 옮기면 도메인을 정해 추가 등록한다 (ngrok처럼 바뀌는 주소로는 시연하지 않는다)

## ② 사용자 흐름 (요청 처리)

1. 사용자가 성향 테스트에서 목표·투자 정보를 입력 → FE가 BE API로 전송해 결과를 받는다
    - 비회원: BE는 채점 결과를 응답에 resultId(UUID)와 함께 돌려준다(MVP-T04). FE는 결과와 resultId를 sessionStorage에 보관한다(탭을 닫으면 사라짐)
    - 로그인·가입 완료 후 저장 여부를 묻고 사용자가 [저장]을 선택하면 FE가 resultId로 결과를 계정에 옮긴다(claim, MVP-T12). 서버가 채점해 둔 값을 옮기므로 FE가 결과를 조작할 수 없다. 다른 계정에서 이미 옮긴 ID나 24시간 지난 미이전 ID는 거부하며 같은 계정의 성공 재요청은 확인할 수 있다(MVP-T12)
2. BE가 답변으로 유형·투자 기간·관심 분야와 위험 한도(riskLimit)를 산출하고, 회원이면 회원당 최신 1건만 덮어써 저장하고(이력은 쌓지 않음) 추천에 사용
3. BE가 DB에 저장된 ETF 데이터로 AI 추천 카드 후보를 골라 반환 (요청 시 외부 API는 호출하지 않음)
    - 추천 점수 = 0.5 × 성향 점수 + 0.5 × 유사도 점수(소프트 점수, MVP-L03~L05). 화면별 입력과 카드 안전 필터를 적용해 점수 상위 3개(MVP-L06)
    - 일반 목록은 추천 점수와 무관하게 사용자가 고른 정렬대로 반환(MVP-L01·L08)
    - 추천 선정은 BE의 규칙 기반 로직이 담당 (AI는 선정에 관여하지 않음). 유사도 점수용 임베딩만 미리 만들어 둔다(MVP-L09)
    - 추천 이유 문장 생성(MVP-L07)은 Next. 도입하면 LLM이 실제 선정에 쓴 값으로만 문장을 만들고, 실패·타임아웃 시 규칙 기반 문구로 대체
4. 사용자가 목록·검색·상세에서 ETF를 탐색하고 관심 ETF로 저장

### 결정 필요 (LLM 도입 후, MVP-L07은 Next)

- [ ]  LLM 동기 호출 vs 미리 생성해 저장
- [ ]  타임아웃과 대체 문구 전환 조건
