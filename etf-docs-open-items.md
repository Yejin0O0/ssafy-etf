# ETF 시작 가이드 문서 미결 목록

문서에 남은 일과 정하지 않은 것을 한곳에서 관리한다.

- 미결 목록은 이 문서 [2절](#2-미결-목록)에서만 관리한다. 레포 문서의 '미정'·'확인 필요'는 2절 번호로 링크한다.
- 표마다 '수정 완료' 칸을 둔다. ✅ 완료(원본 문서를 고쳤음), 🔶 일부(결정했거나 일부만 고쳤음), ⬜ 미완료.
- 정해지면 해당 문서를 고치고 '수정 완료'를 ✅로 바꾼다. ✅ 행은 그 수정을 커밋한 뒤 지운다. 1절 순서도 함께 고친다.
- 지운 뒤에는 완료한 일의 기록을 남기지 않는다. 결정은 각 원본 문서(requirements·design·conventions)와 ADR 변경 이력에 있다.
- 문서 검토 이력: 1·2차 검토(2026-12-05~06)의 기록은 Git 커밋 `181f7af`의 이 파일 4~7절에, 3차 검토(2026-12-07)의 남은 항목은 2절 A18~A28·C14에 있다. 2026-12-07에 완료 기록을 지우고 남은 일만 두었다. 같은 날 레포 전체(main `de3b398`, 원격 `feature/7-account-token-foundation` 포함)를 다시 보고 A29·A30과 2-4의 Next 항목을 더했다.

---

## 1. 남은 일 (우선순위)

남은 일을 정해야 하는 시점으로 나눈다. 1-1은 지금 하고, 1-2부터는 그 시점이 오면 한다.

### 1-1. 기능을 나눠 맡기 전 (지금)

기능을 엔드 투 엔드로 나눠 맡으면 모든 기능에 걸리는 것이다.

| 할 일 | 왜 먼저인가 | 근거 | 수정 완료 |
|---|---|---|---|
| PR 병합 대상 브랜치를 정한다 | 문서와 실제 병합 대상(`main`)이 달랐다. 문서 작업을 마칠 때까지 `main`, 그 뒤 `develop`으로 정했다. 바꾸는 일은 1-5에 있다 | 2-1 A29 | 🔶 결정함 |
| 화면·라우트·권한·로그인 복귀 대응표를 만든다 | FE 라우터, BE 보안 설정, Vite 프록시 대상이 이 표에서 나온다 | 2-1 A17 | ✅ [routes.md](docs/design/routes.md) |
| V2 마이그레이션에 들어갈 테이블의 키·삭제 규칙을 정한다 | `feature/7`의 V1 다음 마이그레이션부터 담당자마다 FK와 삭제 규칙이 어긋나지 않게 한다 | 2-1 A16 | ✅ [erd.md](docs/design/erd.md) 1~6절 |
| `feature/7`의 약관 동의 칼럼을 문서에 맞춘다 | V1에 있던 `terms_version`·`terms_agreed_at`이 erd.md에 없었다 | 2-1 A16, 2-3 D4 | ✅ [erd.md](docs/design/erd.md), [auth.md](docs/design/auth.md) |
| 종가 미갱신 결정(2026-12-07: 그 ETF의 시세만 빠지면 마지막 실제 종가와 날짜를 배지와 함께 표시, 위험 수준은 주간 구간 안의 실제 종가로 계산)을 팀에 공유한다. 같은 날 팀 결정으로 기록한 '해당일 시세 결측 처리'를 바꾼 것이다 | 코드를 막지는 않지만 다음 팀 회의에서 공유한다 | [data-pipeline.md](docs/design/data-pipeline.md) 검증 규칙 | ⬜ 팀 회의 |

- 회원 계정과 로그인 토큰 초안(`.scratch/auth/issues/01`)은 Issue #7로 올라가 `feature/7-account-token-foundation`에서 진행 중이다(그 브랜치에서 초안을 지웠다). 회원·로그인 테이블은 [erd.md](docs/design/erd.md)에 정해져 있으므로 위 일과 함께 진행해도 된다. 병합되면 erd.md 머리말대로 스키마 원본을 Flyway로 옮긴다.

### 1-2. 그 기능을 시작하기 전 (담당자가 정한다)

| 기능 | 할 일 | 언제 | 근거 | 수정 완료 |
|---|---|---|---|---|
| 인증 | 이메일 인증 증표 규칙을 문서로 옮긴다 | 인증 코드 초안을 이슈로 올리기 전 | 2-1 A24 | ✅ [auth.md](docs/design/auth.md) |
| 인증 | 카카오 연결 끊기 알림 처리 조건을 문서로 옮긴다 | 연결 끊기 초안을 이슈로 올리기 전 | 2-1 A25 | ✅ [auth.md](docs/design/auth.md) 04절 |
| 인증 | 약관 문구와 버전 표기 형식을 정한다 | 가입 화면 구현 때 | 2-3 D4 | ⬜ |
| 투자성향 테스트 | 8유형 콘텐츠와 축별 근거 문장을 채우고, 문항 버전이 바뀐 제출과 공유 URL 입력의 규칙을 정한다 | 결과 화면·공유 구현 전 | 2-1 A15·A20·A21 | 🔶 A20·A21 완료, A15 남음 |
| ETF 목록 | 목록 행 구성을 문서로 옮긴다 | 목록 행 초안을 이슈로 올리기 전 | 2-1 A19 | ✅ [etf-list.md](docs/requirements/etf-list.md) L01 보충 |
| 커뮤니티 | FE·BE 도메인 구조와 삭제된 글에 대한 쓰기 규칙을 정한다 | 커뮤니티 구현 전 | 2-1 A22·A23 | ✅ [backend.md](docs/conventions/backend.md), [community.md](docs/requirements/community.md) |
| 데이터 수집·위험 계산 | ETF 데이터·배치 운영 테이블과 공개본 분리 방식, 수동 배치 실행 주체, 초기 적재 실행 시점, 상장일을 모르는 ETF의 판정, 가격 단위 조정 근거를 정한다 | 데이터 수집·위험 계산 구현 전 | 2-1 A16·A27·A28·A30, 2-2 C14 | 🔶 A27·A28·A30 완료 |
| 공통 | 요구사항별 인수 사례와 가짜 데이터를 만든다 | 첫 통합 때 | 2-3 D5 | ⬜ |

### 1-3. 구현하면서 실제 호출로 확인

| 할 일 | 언제 | 근거 | 수정 완료 |
|---|---|---|---|
| C1·C3~C6을 확인한다. 우선순위가 낮다. 해당 출처를 쓰게 되면 수집 이슈의 수용 기준에 넣는다. C7~C13·C15는 2026-12-14~15에 확인했다 | 해당 출처를 쓸 때 | 2-2 | ⬜ |

### 1-4. 시연·검증 준비 때

| 할 일 | 언제 | 근거 | 수정 완료 |
|---|---|---|---|
| CI에 이미지 생성 단계를 붙이고, 동작 중인 검사와 도입 예정 검사를 문서에서 구분할지 정한다 | 시연용 Dockerfile·compose를 만들 때 | 2-1 A18 | ✅ 구분 안 함, 이미지 생성은 ADR 0007 남은 결정 |
| DB 복원 후 인증 상태를 확인하는 조건을 시연 준비에 적는다 | 시연 준비 전 | 2-1 A26 | ✅ 덤프 복원을 가정하지 않음(ADR 0029) |
| 두 노트북을 맞추고 발표 전날 데이터를 최신으로 만든다. 이용 범위와 GMS 전송 전제를 다시 확인한다 | 시연 전 | 2-3 D6 | ⬜ |
| 사용자 검증의 관찰 과업·표본·목표치·일정을 정한다 | 사용자 검증 전 | 2-3 D3 | ⬜ |
| FE·BE 통합 테스트 실행 스크립트를 만든다 | 필요할 때 | 2-3 D2 | ⬜ |

### 1-5. 문서 관리와 Next

| 할 일 | 언제 | 근거 | 수정 완료 |
|---|---|---|---|
| 남은 A~C 항목을 GitHub Issue(`needs-info`)로 올리고 문서 표시를 `#N` 링크로 바꾼다 | 검토를 마칠 때 | 2절 머리말 | ⬜ |
| `develop`을 `main`에 맞추고 GitHub 기본 브랜치를 `develop`으로 바꾼다. 그때까지는 `main`에서 작업한다 | 문서 작업을 마칠 때 | 2-1 A29 | ⬜ |
| MVP 범위 밖 항목을 다시 본다 | 해당 기능을 MVP로 당기거나 Next를 시작할 때 | 2-4 | ⬜ |

2026-12-07: 2차 검토 정리 커밋 `6eb3a88`을 ADR 기준선으로 적었다([adr/README.md](docs/adr/README.md)). 이제 Accepted ADR의 결정은 새 ADR로만 바꾼다.

---

## 2. 미결 목록

2026-12-06부터 이 절이 하나뿐인 미결 목록이다(`.scratch/open-questions.md`를 합치고 지움).

- 정해지면 '위치'의 문서를 고치고 이 목록에서 지운다. 실제 데이터로 확인할 것은 2-2에 다음 번호(C10부터)로 올린다.
- 담당이 '팀'인 항목은 팀에서 정한다.
- 검토를 마치면 남은 A~C 항목을 GitHub Issue(`needs-info`)로 올리고, 문서의 표시를 `#N` 링크로 바꾼다([issue-tracker.md](docs/agents/issue-tracker.md)).

### 2-1. MVP 구현 전에 정해야 하는 것

| # | 질문 | 관련 | 위치 | 담당 | 언제까지 | 수정 완료 |
|---|---|---|---|---|---|---|
| A15 | 8유형 이름·한마디·설명·이미지와 축별 근거 문장 6개. 문항 11개·선택지 ID·거부권·표시 순서·문항 버전 1은 채웠다. 채점·결과 화면·공유 OG·응답 로그(T10)·회원 결과(T12)가 모두 이 원본을 읽는다 | MVP-T05·T07·T09 | [risk-profile-content.md](docs/design/risk-profile-content.md) '미정' 칸 | 테스트 담당 | 결과 화면 구현 전 | 🔶 문항만 |
| A16 | [erd.md](docs/design/erd.md)의 초안 테이블을 묶음별로 확인해 확정한다. 2026-12-07에 요구사항·설계로 전체 ERD 초안을 만들었다. 확정: 인증, 인증 보조, 투자 성향 테스트(결과·응답 로그·이벤트 로그), 관심 ETF, ETF 평가, 커뮤니티. 확인할 순서: ⑤ ETF 데이터와 공개본 분리 방식(7절) → ⑥ 배치 운영(8절). 공개본 분리 방식은 정했다([ADR 0030](docs/adr/0030-published-data-split-hybrid.md), 혼합). ⑤의 나머지(7절 칼럼)와 8절의 `publish_state`는 ETF 테이블 마이그레이션(Issue #28, `V5__create_etf_data_tables.sql`)으로 확정했다. 칼럼 설계는 그 PR에서 팀이 확인한다. 배치 전에 더미 데이터로 목록·상세를 보기 위해 앞당겼다(2026-12-07). ⑥의 나머지는 수집 구현 때 정한다 | 수집 | [erd.md](docs/design/erd.md) | 팀 | ⑤: ETF 테이블 마이그레이션 전, ⑥: 수집 구현 전 | 🔶 1~7절과 `publish_state` 확정, 8절 나머지 남음 |
| A17 | 화면·라우트·권한·로그인 복귀 대응표 | MVP-A03·D01·T09·W03·C01~C03·C07 등 | [routes.md](docs/design/routes.md) 새 문서. 링크: CLAUDE.md, docs/README.md, API 규약 9절, FE 규약 | 팀 | 수직 기능 구현 전 | ✅ |
| A18 | FE·BE CI 워크플로는 만들었다(2026-12-07, `frontend-ci.yml`·`backend-ci.yml`, 실행 명령과 변경 경로 조건은 각 규약과 맞춤). 남은 것: [ADR 0007](docs/adr/0007-single-server-docker-compose.md)의 이미지 생성 단계(Dockerfile과 시연용 compose가 아직 없다), 동작 중인 검사와 도입 예정 검사를 문서에서 구분할지. 정함: 구분하지 않는다(규약의 검사는 모두 돌고 있다). 이미지 생성은 Dockerfile·compose 이슈에서 넣고 ADR 0007 남은 결정에 적었다 | 공통 | [워크플로 목록](.github/workflows/) | FE·BE | 시연용 Dockerfile·compose를 만들 때 | ✅ |
| A19 | 일반 목록의 행 구성 원본: 행 필드·표시 단위·행 클릭 동작을 L01에 적고 검색·관심 목록이 참조하게 한다. 상장폐지 행, 상단 날짜와 다른 행(종가 미갱신)도 적는다. 지금은 초안에만 있다 | MVP-L01·S02·W03 | [etf-list.md](docs/requirements/etf-list.md) L01, 목록 행 초안 `.scratch/etf-list/issues/05-list-row-display.md` (삭제됨, #65) | 팀 | 목록 행 초안을 이슈로 올리기 전 | ✅ [etf-list.md](docs/requirements/etf-list.md) L01 보충, [design-system.md](docs/design/design-system.md) 숫자 표시 |
| A20 | 진행 중 문항 버전이 바뀌었을 때의 제출 규칙: 채점 버전, 그 버전의 11문항·선택지 검증, 지원을 끝낸 버전의 재시작 안내. 문항 중복·빠진 응답·다른 문항의 선택지·지원하는 구버전 제출 사례 | MVP-T02~T04 | [risk-profile.md](docs/requirements/risk-profile.md), [테스트 콘텐츠](docs/design/risk-profile-content.md#5-문항-버전) | 테스트 담당 | 테스트 제출 구현 전 | ✅ [risk-profile.md](docs/requirements/risk-profile.md) T04 보충, [risk-profile-content.md](docs/design/risk-profile-content.md) 5절, [api.md](docs/conventions/api.md), [erd.md](docs/design/erd.md) 3-2 `result_id` |
| A21 | 공유 URL `period`·`topic`·`ref`의 직렬화와 빠지거나 알 수 없는 값의 처리: 태그·이동·집계 결과, '상관없음'·한글·`AI·기술` 왕복 보존, 새 창에서도 같은 유형 | MVP-T08~T11 | [risk-profile.md](docs/requirements/risk-profile.md), [테스트 콘텐츠](docs/design/risk-profile-content.md) | 테스트 담당 | 공유 구현 전 | ✅ [risk-profile.md](docs/requirements/risk-profile.md) T08·T09 보충, [risk-profile-content.md](docs/design/risk-profile-content.md) 6절 |
| A22 | 커뮤니티의 FE·BE 도메인과 다른 도메인을 읽는 방법 | MVP-C01~C10 | [backend.md](docs/conventions/backend.md) 3절 도메인 표 | FE·BE | 커뮤니티 구현 전 | ✅ |
| A23 | 삭제된 글을 열어 둔 사용자의 댓글 쓰기 | MVP-C05~C09 | [community.md](docs/requirements/community.md) C05~C09 공통, [erd.md](docs/design/erd.md) 6절, [api.md](docs/conventions/api.md) `POST_NOT_FOUND` | 팀 | 커뮤니티 댓글 구현 전 | ✅ |
| A24 | 이메일 인증 성공에서 가입까지의 증표 | MVP-A01 | [auth.md](docs/design/auth.md) 정책 표, [erd.md](docs/design/erd.md) 2절, [api.md](docs/conventions/api.md) `AUTH_VERIFICATION_PROOF_EXPIRED`, [GLOSSARY.md](GLOSSARY.md) 인증 증표, 초안 02·03 | 팀 | 인증 코드 초안을 이슈로 올리기 전 | ✅ |
| A25 | 카카오 연결 끊기 알림을 탈퇴 처리하기 전의 조건 | MVP-A06 | [auth.md](docs/design/auth.md) 04절 '카카오 연결 끊기 알림', 초안 12 | 팀 | 연결 끊기 초안을 이슈로 올리기 전 | ✅ |
| A26 | DB 덤프를 복원했을 때 덤프 이후의 탈퇴·로그아웃이 되살아나지 않게 하는 조건. 정함: 덤프 복원 자체를 가정하지 않는다. 예비 노트북도 따로 적재하고 시연 회원은 가입으로 만들며, 노트북 시연 중 백업은 하지 않는다 | MVP-A02·A06 | [ADR 0029](docs/adr/0029-no-db-dump-restore.md), [ADR 0007](docs/adr/0007-single-server-docker-compose.md) | 팀 | 시연 준비 전 | ✅ |
| A27 | 수동 배치 실행·상태 조회를 허용하는 주체와 검사 위치. 정함: `ADMIN` 역할만, `/api/v1/admin/batch/...`를 보안 설정에서 막는다(비로그인 401, USER 403). ADMIN은 SQL로 역할을 바꿔 만든다. 두 번째 요청은 기존 실행 상태를 받는다 | 공통 | [data-pipeline.md](docs/design/data-pipeline.md) 실행 방식, [auth.md](docs/design/auth.md) 역할, [API 규약](docs/conventions/api.md) 9절, [local-db.md](docs/conventions/local-db.md) 7절 | BE | 수동 실행 API 구현 전 | ✅ |
| A28 | 상장일을 모르는 ETF의 짧은 시세 이력 판정: 156주가 모두 있는 경우와 일부만 있는 경우의 처리, 다른 근거로 신규 상장을 확인할 수 있는 조건(신규 상장이면 자산 분류 대체, 이력 누락이면 미확인). 정함: 156주가 다 있으면 그대로 계산, 일부만 있으면 KRX 시세 첫 등장일이 초기 적재 시작일보다 뒤일 때 신규 상장으로 본다. 상장일 칸은 채우지 않는다 | MVP-D05·L06 | [risk-level.md](docs/design/risk-level.md) 1-1·1-4, [field-mapping.md](docs/data/field-mapping.md) 상장일 | BE | 위험 수준 계산 구현 전 | ✅ |
| A29 | PR 병합 대상 브랜치: CONTRIBUTING·CLAUDE.md·PR 템플릿은 `develop`을 기본 브랜치이자 PR 대상으로 적는다. 실제로는 PR #2·#4·#6이 `main`에 Squash 병합됐고 `develop`은 첫 커밋 `68ff101`에 머물러 있다. 2026-12-07 결정: 문서 작업을 마칠 때까지는 `main`에서 계속 작업하고, 마치면 `develop`으로 바꾼다. 그때 `develop`을 `main`에 맞추고 GitHub 기본 브랜치를 `develop`으로 바꾼다. 그때까지 문서의 `develop` 표기는 그대로 둔다 | 공통 | [CONTRIBUTING.md](CONTRIBUTING.md) 브랜치 전략, [CLAUDE.md](CLAUDE.md) 개발 흐름 6, [PR 템플릿](.github/pull_request_template.md) | 팀 | 문서 작업을 마칠 때 | 🔶 결정함, 브랜치 전환 남음 |
| A30 | 초기 적재(3년 시세 이력)의 실행 시점. 정함: 따로 담당을 두지 않는다. 시연 노트북(예비 포함)은 시연 3일 전까지 적재·첫 공개, 로컬은 각자 자기 KRX 키로 적재한다. 덤프는 쓰지 않는다(ADR 0029). 휴장일 자료 확보는 C13이다 | MVP-D05·L06 | [data-pipeline.md](docs/design/data-pipeline.md) 초기 적재, [local-db.md](docs/conventions/local-db.md) 6절 | BE | 데이터 수집 구현 전 | ✅ |
| A31 | 추천 모델의 라벨 기준: 관심 ETF와 후보 ETF가 '함께 볼 만한가'를 무엇으로 정할지. 실제 데이터로 기준별 결과 차이를 실험한 뒤 정한다. 라벨 기준을 그대로 입력 피처로 넣지 않는다 | REC-01·REC-02 | [recommendation-model.md](docs/requirements/recommendation-model.md) REC-01, [ADR 0039](docs/adr/0039-similarity-rerank-model-logistic-regression.md) | 예진 | 라벨링 시작 전 | ⬜ |
| A32 | ETF BOT의 상대 판단 라벨('싼 편이야' 등 서버가 계산한 라벨)을 LLM에 보낼지. 원 데이터로 계산한 값이라 데이터 이용 조건을 확인해야 한다. 보내지 않으면 서버가 문장 끝에 붙이는 고정 문구로만 쓴다 | BOT-03 | [etf-bot.md](docs/requirements/etf-bot.md) BOT-03, [ADR 0036](docs/adr/0036-bot-answers-with-placeholders.md) | 예진 | 챗봇 API 구현 전 | ⬜ |
| A33 | ETF BOT 투자 목적별 시작하기(BOT-06)와 노션 확장 기능 5번의 겹침: 어느 쪽에 둘지, 안내문을 같이 쓸지 | BOT-06 | [etf-bot.md](docs/requirements/etf-bot.md) BOT-06 | 팀 | 챗봇 화면 구현 전 | ⬜ |
| A34 | ETF BOT 질문 수 한도 숫자(요청자마다, 기간). 요청별 토큰 로그를 실측한 뒤 크레딧(팀 30,000)에 맞춰 정한다 | BOT-01 | [etf-bot.md](docs/requirements/etf-bot.md) BOT-01, [ADR 0037](docs/adr/0037-bot-llm-spring-ai-sse.md) | 예진 | 시연 전 | ⬜ |
| A35 | GMS 키 만료 시각(2026-12-24, 시연 당일)의 정확한 시각과 만료 뒤 처리. 만료되면 LLM 답과 새 임베딩을 만들 수 없다 | BOT-01~BOT-05, MVP-L09 | [ADR 0037](docs/adr/0037-bot-llm-spring-ai-sse.md) 결과, [ADR 0024](docs/adr/0024-embedding-mysql-in-memory-gms.md) | 예진 | 시연 준비 전 | ⬜ |
| A36 | 'A랑 비슷한 ETF'(BOT-04)를 위한 추천 API의 기준 ETF 종목코드 파라미터: 이름, 회원·비회원 처리, 기준 ETF 자신·관심 ETF 제외, 기준 ETF·임베딩이 없을 때 응답. 같은 카드 안전 필터를 거친다. 추천 API는 명남 영역이라 합의가 필요하다 | BOT-04, REC-03 | [etf-bot.md](docs/requirements/etf-bot.md) BOT-04, [ADR 0039](docs/adr/0039-similarity-rerank-model-logistic-regression.md) 결과 | 예진·명남 | BOT-04 구현 전 | ⬜ |

### 2-2. 데이터 수집을 구현할 때 확인할 것

실제 호출로 확인하면 된다. 수집 배치 이슈의 수용 기준에 넣어도 된다.

| # | 확인할 것 | 위치 | 수정 완료 |
|---|---|---|---|
| C1 | ⚠ 표시 필드: KRX 투자자별 이름 없는 키, 한투 순매수 거래대금 단위, 공공데이터포털 시세 필드, SEC 티커 속성 유무, 해외 운용사 파일의 머리글 줄 수 | [fields.md](docs/data/fields.md) | ⬜ |
| C3 | FMP 무료 플랜이 미국 ETF 구성·분배금까지 주는지, 저장·표시 조건 | [sources.md](docs/data/sources.md) | ⬜ |
| C4 | 공공데이터포털 '실시간' 표기와 실제 지연(다음 영업일 13시 이후)의 차이 | [sources.md](docs/data/sources.md) 출처별 갱신 | ⬜ |
| C5 | 한국투자증권 Open API의 ETF 실수신, 지연, 인증·표시 권한 | [sources.md](docs/data/sources.md) 출처별 갱신 | ⬜ |
| C6 | SEC N-PORT 월별 공개의 적용 시점 | [sources.md](docs/data/sources.md) 출처별 갱신 | ⬜ |
| C14 | 가격 단위 조정(분할·병합 등)을 확인하고 해제하는 근거: 확인 근거·대상 종목·효력일·비교 가능한 시세 구간·재계산 조건. 조정 확인, 단순 급등락, 해제 세 사례를 구별하고, 실제로 확보할 수 있는 근거는 수집 담당이 확인한 뒤 채택한다 | [field-mapping.md](docs/data/field-mapping.md) 확인되지 않은 Key, [risk-level.md](docs/design/risk-level.md) 1-1·4-5 | ⬜ |

### 2-3. 작은 것

| # | 질문 | 위치 | 수정 완료 |
|---|---|---|---|
| D2 | FE·BE 통합 테스트 실행 스크립트 | [README.md](README.md) 실행과 테스트 | ⬜ |
| D3 | 사용자 검증의 관찰 과업·표본·목표치·일정(지표 식은 T11에 있다). 사용자 검증 전에 정한다 | [overview.md](docs/product/overview.md), [risk-profile.md](docs/requirements/risk-profile.md) T11 | ⬜ |
| D4 | 약관 문구와 버전 표기 형식(`terms_version VARCHAR(20)`, 예: 날짜형). 가입 화면 구현 때 정한다. 동의한 버전과 시각은 저장하기로 했다(2026-12-07, [erd.md](docs/design/erd.md) `member`) | [auth.md](docs/requirements/auth.md) A01 | ⬜ |
| D5 | 요구사항별 인수 사례와 가짜 데이터. 첫 통합 때 만든다 | [requirements/](docs/requirements/README.md) | ⬜ |
| D6 | 시연 준비: 두 노트북을 최신 코드로 맞추고 각자 적재·시연 회원 가입을 마친 뒤(덤프 없음, [ADR 0029](docs/adr/0029-no-db-dump-restore.md)) 발표 전날 데이터를 최신으로 만든다. 이용 범위(지정된 인원 시연)와 GMS 전송 전제를 시연 전에 다시 확인한다 | [ADR 0007](docs/adr/0007-single-server-docker-compose.md), [sources.md](docs/data/sources.md) 이용 범위 | ⬜ |
| D7 | 실시간 시세 초안이 가리키던 'Notion ADR(page/size)'를 ADR 0013 링크로 바꾼다 | [.scratch/etf-list/issues/07](.scratch/etf-list/issues/07-list-realtime-price.md) | ✅ |

### 2-4. Next라서 지금 정하지 않는 것

MVP 범위 밖이다. 해당 기능을 MVP로 당기거나 Next를 시작할 때 다시 본다.

| 질문 | 관련 | 위치 | 수정 완료 |
|---|---|---|---|
| 계정 연결 시 관심 ETF·성향 결과·평가 병합 규칙 | MVP-A08 | [auth.md](docs/requirements/auth.md) A08 | ⬜ |
| 관심 ETF 페이지 진입점(마이페이지 메뉴·헤더·하단 탭·홈 영역 중), 비회원에게 보일지. 헤더 닉네임 메뉴의 '관심 ETF' 하나로 정하고 비회원에게는 보이지 않게 했다. MVP로 옮김(2026-12-16, #294) | MVP-W04 | [interest-etf.md](docs/requirements/interest-etf.md) W04, [user-flow.md](docs/product/user-flow.md) | ✅ |
| 커뮤니티 게시글 검색 방식, 이미지 첨부 개수·용량·저장소, ETF별 글 모아보기의 태그 필터·노출 방식 | MVP-C12·C14·C16 | [community.md](docs/requirements/community.md) Next | ⬜ |
| 비슷한 ETF의 겹침 기준 | MVP-D10 | [etf-detail.md](docs/requirements/etf-detail.md) D10 | ⬜ |
| 괴리율 경고 배지 기준값 | MVP-D12 | [etf-detail.md](docs/requirements/etf-detail.md) D12 | ⬜ |
| 가격 차트 기간 선택 옵션 | MVP-D13 | [etf-detail.md](docs/requirements/etf-detail.md) D13 | ⬜ |
| ETFro 추적오차 값의 정의(거래소 값과 같은지, 일별인지 기간인지) | MVP-D14 | [etf-detail.md](docs/requirements/etf-detail.md) D14 | ⬜ |
| 자연어 검색 상세 | MVP-L10 | [etf-list.md](docs/requirements/etf-list.md) L10 | ⬜ |
| AI(LLM) 모델·호출 위치, 동기 호출 vs 미리 생성, 타임아웃·대체 문구 조건, 생성 결과 검토 기준 | MVP-L07·L10 | [architecture.md](docs/design/architecture.md) 기술 스택 AI(LLM), [sources.md](docs/data/sources.md) | ⬜ |
