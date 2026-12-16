# 결정 기록 (ADR)

되돌리기 어렵거나 이유를 남겨야 하는 결정을 한 파일에 하나씩 적는다. 결정을 바꿀 때는 기존 파일을 고치지 않고 새 ADR을 쓴 뒤, 기존 ADR의 상태를 `Superseded by NNNN`으로 바꾼다. 문구를 맞추는 정도의 개정은 기존 파일의 "변경 이력"에 적는다.

**기준선.** 2차 문서 검토 정리를 마친 커밋 `6eb3a88`(2026-12-07)을 기준선으로 한다. 기준선 이전의 수정은 초기 작성으로 보고, 결정이 바뀐 경우 변경 이력에 "기준선 이전 결정 변경: 이전 → 현재, 이유"를 한 줄 남긴다. 기준선 이후에는 위 규칙대로 새 ADR을 쓴다.

- 새 ADR은 [template.md](template.md)를 복사해 다음 번호로 만든다. 파일 이름은 `NNNN-영문-요약.md`.
- 상태: `Proposed`(제안) → `Reviewing`(검토 중) → `Accepted`(채택) / `Superseded by NNNN`(대체됨)
- 영역: 제품 · Architecture · FE · BE · 데이터
- ADR을 추가하거나 상태를 바꾸면 아래 목록도 같은 PR에서 고친다.

## 목록

| 번호 | 제목 | 상태 | 영역 | 날짜 |
|---|---|---|---|---|
| [0001](0001-search-result-screen-separate-from-list.md) | 검색 결과 화면은 일반 목록과 분리한다 | Superseded by 0004 | 제품 | 2026-12-02 |
| [0002](0002-natural-language-search-via-same-search-box.md) | 자연어 검색은 같은 검색창과 같은 API로 들어온다 | Accepted | 제품 | 2026-12-02 |
| [0003](0003-email-and-kakao-accounts-not-linked.md) | 이메일 계정과 카카오 계정은 연결하지 않는다 | Accepted | 제품 | 2026-12-02 |
| [0004](0004-search-narrows-general-list.md) | 검색은 일반 목록을 좁힌다 | Accepted (0001을 대체한다) | 제품 | 2026-12-02 |
| [0005](0005-tech-stack-vue-spring-mysql.md) | 기술 스택 : Vue 3 · Spring Boot · MySQL | Accepted | Architecture | 2026-11-30 |
| [0006](0006-single-spring-boot-with-scheduled-batch.md) | 서버 구성 : 단일 Spring Boot + @Scheduled 배치 | Accepted | Architecture | 2026-11-30 |
| [0007](0007-single-server-docker-compose.md) | 배포 구성 : 서버 1대 + docker compose | Accepted (덤프·백업은 0029가 대체한다) | Architecture | 2026-12-03 |
| [0008](0008-mybatis-for-data-access.md) | BE 데이터 접근 : MyBatis | Accepted | BE | 2026-11-30 |
| [0009](0009-jwt-refresh-token-rotation.md) | 인증 : JWT + Refresh 토큰 DB 저장 + Rotation | Accepted | Architecture | 2026-11-30 |
| [0010](0010-code-first-api-spec.md) | API 명세 작성 방식 : 코드 우선 + 구현 PR 하나 | Accepted | Architecture | 2026-11-30 |
| [0011](0011-no-success-response-wrapper.md) | API 성공 응답 : 공통 래퍼 없이 반환 | Accepted | Architecture | — |
| [0012](0012-rfc9457-problem-details.md) | API 오류 응답 : RFC 9457 Problem Details + 문자열 오류 코드 | Accepted | Architecture | — |
| [0013](0013-page-size-pagination.md) | 목록 페이지네이션 : page/size 방식 | Accepted | Architecture | — |
| [0014](0014-npm-package-manager.md) | FE 패키지 매니저 : npm | Accepted | FE | — |
| [0015](0015-tanstack-query-server-state.md) | FE 서버 상태 관리 : TanStack Query | Accepted | FE | 2026-11-30 |
| [0016](0016-openapi-typescript-axios.md) | FE API 호출 : openapi-typescript + axios | Accepted | FE | — |
| [0017](0017-vite-proxy-relative-api-path.md) | 개발 환경 연결 : Vite 프록시 + /api 상대 경로 | Accepted | FE | 2026-11-30 |
| [0018](0018-guest-data-in-session-storage.md) | 비회원 테스트 결과 보관과 로그인 후 처리 | Accepted | FE | 2026-11-30 |
| [0019](0019-risk-profile-naming.md) | 투자성향 기능 이름 : 개발은 투자성향(riskProfile), 사용자 노출은 투자 스타일 | Accepted | Architecture | 2026-12-01 |
| [0020](0020-risk-profile-separate-test-be-scoring.md) | 투자성향 입력 방식 : 홈 3문항 칩 대신 별도 테스트 + BE 채점 | Accepted | Architecture | 2026-12-01 |
| [0021](0021-risk-level-direction.md) | 위험 수준 방향 : 금투협과 같은 방향(1 = 가장 위험), 한도는 '위험 한도'로 부르고 비교는 함수로만 | Accepted | Architecture | 2026-12-02 |
| [0022](0022-general-list-no-exclusion.md) | 일반 목록은 어떤 ETF도 빼거나 묶거나 내리지 않는다 | Accepted | 제품 | 2026-12-02 |
| [0023](0023-ai-card-excludes-stale-data.md) | AI 추천 카드는 5거래일 이상 오래된 데이터의 ETF를 뺀다 | Superseded by 0028 | 제품 | 2026-12-03 |
| [0024](0024-embedding-mysql-in-memory-gms.md) | ETF 임베딩 : SSAFY GMS의 text-embedding-3-small + MySQL 저장 + 메모리 계산 | Accepted | Architecture | 2026-12-04 |
| [0025](0025-tailwind-css-v4.md) | FE 스타일링 : Tailwind CSS v4 + 디자인 토큰 | Accepted | FE | 2026-12-06 |
| [0026](0026-storybook-ui-catalog.md) | FE UI 확인 : Storybook으로 토큰과 공통 컴포넌트를 보여준다 | Proposed | FE | 2026-12-06 |
| [0027](0027-missing-reasons-map.md) | 결측 사유는 BE가 판정해 응답의 `missingReasons`로 보낸다 | Accepted | Architecture | 2026-12-07 |
| [0028](0028-ai-card-stale-check-uses-price-and-etfro-date.md) | AI 추천 카드의 오래된 데이터 판단은 가격 기준일과 ETFro 마지막 성공 수집일 중 오래된 날로 한다 | Accepted (0023을 대체한다) | 제품 | 2026-12-07 |
| [0029](0029-no-db-dump-restore.md) | 시연과 개발에서 DB 덤프를 복원해 쓰지 않는다 | Accepted (0007 일부를 대체한다) | Architecture | 2026-12-07 |
| [0030](0030-published-data-split-hybrid.md) | 공개본은 쌓는 테이블은 공개 기준일로, 덮어쓰는 테이블은 준비 테이블로 나눈다 | Accepted | 데이터 | 2026-12-07 |
| [0031](0031-separate-dummy-db.md) | 더미 데이터는 운영 DB와 떨어진 더미 DB에 dummy 프로필로만 넣는다 | Accepted | Architecture | 2026-12-08 |
| [0032](0032-home-is-landing.md) | `/`를 ETF 목록이 아닌 랜딩으로 둔다 | Accepted | 제품 | 2026-12-08 |
| [0033](0033-index-category-separate-from-themes.md) | 홈 INDEX는 `themes` 사전과 분리한다 | Accepted | 데이터 | 2026-12-08 |
| [0034](0034-home-etf-index-api.md) | 홈 캐러셀은 전용 BE API `GET /api/v1/home/etf-index`로 제공한다 | Accepted | Architecture | 2026-12-08 |
| [0035](0035-overseas-listed-etf-out-of-scope.md) | 해외 상장 ETF는 서비스 범위에 넣지 않는다 | Accepted | 제품 | 2026-12-14 |
| [0036](0036-bot-answers-with-placeholders.md) | ETF BOT의 LLM은 숫자를 보지 않고 자리표시자로 쓰며 서버가 값을 채운다 | Accepted | Architecture | 2026-12-16 |
| [0037](0037-bot-llm-spring-ai-sse.md) | ETF BOT의 LLM 호출은 Spring AI와 SSE 스트리밍으로 하고 GMS gpt-4o-mini를 쓴다 | Accepted | Architecture | 2026-12-16 |
| [0038](0038-bot-blocks-forbidden-questions-before-llm.md) | ETF BOT은 금지 질문을 LLM 전에 임베딩 유사도로 막고, 답을 걸러 고정 안내를 붙인다 | Accepted | 제품 | 2026-12-16 |
| [0039](0039-similarity-rerank-model-logistic-regression.md) | 유사도 재정렬 모델은 팀 라벨로 로지스틱 회귀를 학습하고, 가중치 JSON을 Spring이 읽어 설정으로 전환한다 | Accepted | Architecture | 2026-12-16 |
