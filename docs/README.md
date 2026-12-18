# 문서 안내

개발에 쓰는 문서의 원본은 이 레포다. 노션은 회의록·일정·회고처럼 사람이 보는 기록만 관리하고, 레포와 맞추지 않는다.
문서를 바꾸면 코드와 같은 PR에 넣는다.

**문서끼리 내용이 다르면 이 순서를 따른다: requirements > adr > design > product.**
`requirements/`(기능 명세)가 기능 규칙의 기준이다. `product/`는 배경 설명이고, ADR의 "맥락" 절은 결정 당시 기록이라 지금 규칙과 다를 수 있다. 다른 부분을 발견하면 아래 문서를 requirements에 맞춰 고친다.

- `data/`(출처·필드 매핑·분류 규칙)는 design과 같은 순위로 본다.
- `conventions/`는 코드 작성 방법이다. 기능 규칙과 겹치면 requirements를 따른다.
- [GLOSSARY.md](../GLOSSARY.md)는 용어 이름의 기준이다. 뜻이 requirements와 다르면 GLOSSARY를 requirements에 맞춘다.

## 상태 표시

각 문서는 다음 중 하나로 관리한다.

| 표시 | 뜻 | 관리 방법 |
|---|---|---|
| [유지] | 지금 규칙. 코드와 같이 맞춘다 | 규칙이 바뀌면 같은 PR에서 고친다 |
| [기록] | 결정 당시 기록 | 고치지 않고, 바뀌면 새 문서나 개정 표시를 단다 |
| [초안] | 아직 시작하지 않은 작업 | 작업을 시작하면 GitHub Issue로 옮기고 지운다 |
| [배경] | 왜 만드는지 설명 | 크게 바뀔 때만 고친다. 규칙은 requirements를 본다 |
| [임시] | 다른 원본이 생길 때까지 쓰는 문서 | 원본이 생기면 지운다 |

## 레포 루트

| 문서 | 상태 | 내용 |
|---|---|---|
| [../README.md](../README.md) | 유지 | 프로젝트 소개, 폴더 구조, 실행·테스트 |
| [../CONTRIBUTING.md](../CONTRIBUTING.md) | 유지 | 기능 개발 흐름, 완료 기준, 라벨·브랜치·Issue·PR·커밋, 코드 리뷰 |
| [../CLAUDE.md](../CLAUDE.md) | 유지 | 에이전트 작업 안내 (작업별로 볼 문서) |
| [../GLOSSARY.md](../GLOSSARY.md) | 유지 | 도메인 용어와 코드 표기 |
| [../.scratch/](../.scratch/) | 초안 | 기능별 이슈 초안. 흐름은 [agents/issue-tracker.md](agents/issue-tracker.md) |
| [../.claude/](../.claude/) | 유지 | 팀 공용 Claude Code 플러그인 설정, `/issue` · `/start` · `/pr` · `/ship` 명령 |
| [../.github/](../.github/) | 유지 | Issue·PR 템플릿, 알림·문서 검사 워크플로 |

## 제품: 무엇을, 왜 만드나

| 문서 | 상태 | 내용 |
|---|---|---|
| [requirements/](requirements/README.md) | 유지 | 요구사항 (`MVP-*`, 비교는 `CMP-*`, ETF 소식은 `UPD-*`), 대분류별 파일 |
| [product/overview.md](product/overview.md) | 배경 | 서비스 비전, 대상, MVP 범위, 데이터 신뢰 기준, 콜드 스타트, 시장 배경 |
| [product/user-flow.md](product/user-flow.md) | 배경 | 사용자 시나리오, User Flow, 검색·조회·추천 흐름 |

## 설계: 어떻게 만드나

| 문서 | 상태 | 내용 |
|---|---|---|
| [design/architecture.md](design/architecture.md) | 유지 | 기술 구성, 실행·배포 환경, 요청 처리 흐름 |
| [design/auth.md](design/auth.md) | 유지 | 인증·보안 설계 |
| [design/routes.md](design/routes.md) | 유지 | 화면 주소, 화면 권한, 로그인 뒤 돌아올 곳 |
| [design/data-pipeline.md](design/data-pipeline.md) | 유지 | ETF 데이터 수집 배치 규칙 |
| [design/recommendation-example.md](design/recommendation-example.md) | 유지 | 화면별 추천 점수·후보 선정 계산 예시 |
| [design/risk-level.md](design/risk-level.md) | 유지 | 위험 수준 6단계 경계·대체 기준, 위험 한도값, 계산 예 |
| [design/risk-profile-content.md](design/risk-profile-content.md) | 유지 | 투자 스타일 테스트 문항·선택지 ID, 유형·근거 문구, 문항 버전 |
| [design/updates-content.md](design/updates-content.md) | 유지 | ETF 소식의 기본 개념 카드, 템플릿, 기본 문구, 해설 스키마, 금지 표현 |
| [design/server-migration.md](design/server-migration.md) | 유지 | 노트북 시연 기준으로 정한 것과 서버로 옮길 때 할 일 |
| [design/design-system.md](design/design-system.md) | 유지 | 화면 기준: 디자인 토큰, 공통 UI 규칙, 캐릭터 사용 |
| [design/erd.md](design/erd.md) | 임시 | 테이블 정의. Flyway 마이그레이션이 생기면 그쪽이 원본 |
| [data/sources.md](data/sources.md) | 유지 | 데이터 출처, 이용 조건, 갱신 주기 |
| [data/fields.md](data/fields.md) | 유지 | 출처별 응답 필드 |
| [data/field-mapping.md](data/field-mapping.md) | 유지 | MVP 기능별 원본 필드·단위·검증 상태와 결측 결정 |
| [data/updates-sources.md](data/updates-sources.md) | 기록 | ETF 소식(MVP 밖) 출처 조사: DART·SEC·ECOS·GMS 실측과 이용 조건 |
| [data/classification.md](data/classification.md) | 유지 | ETF 분류 컬럼(자산 유형·투자 지역·테마·시장대표·단기 자금용) 규칙 |
| [adr/](adr/README.md) | 기록 | 결정 기록 목록과 상태, 새 ADR 템플릿 |

API 명세의 원본은 Swagger UI(`/swagger-ui.html`)다 ([0010](adr/0010-code-first-api-spec.md)).
큰 기능의 설계를 따로 적을 때는 `design/<기능>.md`로 두고 [기록]으로 관리한다.

## 규칙: 어떻게 함께 작업하나

| 문서 | 상태 | 내용 |
|---|---|---|
| [conventions/api.md](conventions/api.md) | 유지 | API 규약 |
| [conventions/frontend.md](conventions/frontend.md) | 유지 | FE 컨벤션 |
| [conventions/backend.md](conventions/backend.md) | 유지 | BE 컨벤션 |
| [conventions/github-notify.md](conventions/github-notify.md) | 유지 | GitHub 이슈·PR 알림 연동 |
| [conventions/local-db.md](conventions/local-db.md) | 유지 | 로컬 MySQL의 DB·계정 공통값과 구축 순서 |
| [agents/](agents/) | 유지 | 에이전트 스킬용 규칙 (이슈 트래커, 트리아지 라벨, 도메인 문서) |

## 아직 확정되지 않은 것

- ADR 중 Proposed·Reviewing 상태인 것: [ADR 목록](adr/README.md)에서 상태를 본다(2026-12-09 기준 0026 Storybook이 Proposed).
- [design/erd.md](design/erd.md)는 전체 테이블을 정리한 임시 문서다. 절마다 확정·초안을 표시하고, 초안은 미결 목록 A16에서 묶음별로 확정한다. 칼럼 타입과 인덱스는 마이그레이션을 만들 때 정한다.
- 문서 곳곳의 "확인 필요"·"미정" 항목은 [미결 목록](../etf-docs-open-items.md#2-미결-목록)에 모아 두었다. MVP 구현 전에 정할 것(A), 데이터 수집을 구현할 때 확인할 것(C) 순으로 본다. 남은 일의 순서는 같은 문서 [1절](../etf-docs-open-items.md#1-남은-일-우선순위)에 있다.
