# ETF 시작 가이드

ETF에 처음 투자하는 사람이 자신에게 맞는 ETF를 찾도록 돕는 서비스다. Vue 3 + Spring Boot + MySQL 모노레포(`frontend/`, `backend/`, `docs/`).

## 먼저 볼 것

- 프로젝트 소개와 실행: [README.md](README.md)
- 개발 흐름과 Git·PR 규칙: [CONTRIBUTING.md](CONTRIBUTING.md)
- 문서 안내와 상태 표시: [docs/README.md](docs/README.md)
- 용어: [GLOSSARY.md](GLOSSARY.md). 코드·문서·이슈·테스트 이름에 이 용어를 쓰고 `_Avoid_` 말은 쓰지 않는다. 새 용어는 코드에 쓰기 전에 먼저 추가한다.
- 문서끼리 다르면 **requirements > adr > design > product** 순서를 따른다. 다른 곳을 발견하면 사용자에게 알리고 아래 문서를 requirements에 맞춘다.
- ADR과 어긋나는 일을 하게 되면 조용히 넘어가지 말고 "ADR 00NN과 어긋난다"고 밝힌다. 새 ADR은 [docs/adr/template.md](docs/adr/template.md)로 만들고 [목록](docs/adr/README.md)을 함께 고친다.

## 작업별로 볼 문서

| 작업 | 문서 |
|---|---|
| 기능 규칙·범위 확인 | [docs/requirements/](docs/requirements/README.md) (`MVP-*`, 비교는 `CMP-*`, ETF 소식은 `UPD-*` ID) |
| 이슈 초안 쓰기, GitHub Issue로 올리기 | [docs/agents/issue-tracker.md](docs/agents/issue-tracker.md), 초안은 [.scratch/](.scratch/) |
| API 추가·변경 | [docs/conventions/api.md](docs/conventions/api.md). 명세 원본은 코드(springdoc → Swagger UI, [ADR 0010](docs/adr/0010-code-first-api-spec.md)) |
| FE 코드 | [docs/conventions/frontend.md](docs/conventions/frontend.md) |
| 화면·스타일 | [docs/design/design-system.md](docs/design/design-system.md), [ADR 0025](docs/adr/0025-tailwind-css-v4.md), Storybook([ADR 0026](docs/adr/0026-storybook-ui-catalog.md)) |
| BE 코드 | [docs/conventions/backend.md](docs/conventions/backend.md) |
| 화면 주소·화면 권한·로그인 뒤 복귀 | [docs/design/routes.md](docs/design/routes.md) |
| 인증·토큰·보안 | [docs/design/auth.md](docs/design/auth.md) |
| 테이블 | [docs/design/erd.md](docs/design/erd.md) (임시, Flyway가 생기면 그쪽이 원본) |
| ETF 데이터 수집·배치 | [docs/design/data-pipeline.md](docs/design/data-pipeline.md), [docs/data/](docs/data/sources.md) |
| ETF 분류 컬럼 | [docs/data/classification.md](docs/data/classification.md) |
| ETF 소식 규칙·해설 문구 | [docs/requirements/updates.md](docs/requirements/updates.md), [docs/design/updates-content.md](docs/design/updates-content.md), [ADR 0038](docs/adr/0038-update-explanation-batch-llm.md) |
| 추천 점수·AI 추천 카드 | [docs/requirements/etf-list.md](docs/requirements/etf-list.md)의 MVP-L03~L06 |
| 위험 수준·위험 한도 계산 | [docs/design/risk-level.md](docs/design/risk-level.md) |
| 투자 스타일 테스트 문항·유형 문구 | [docs/design/risk-profile-content.md](docs/design/risk-profile-content.md) |
| 기능 개발 흐름·완료 기준, 브랜치·커밋·PR·리뷰 | [CONTRIBUTING.md](CONTRIBUTING.md), 템플릿은 [.github/](.github/) |

## 개발 흐름

1. requirements에서 규칙과 수용 기준을 확인한다. 불명확하면 임의로 정하지 않고 묻는다.
2. `.scratch` 초안을 GitHub Issue로 올리고 초안을 지운다.
3. 브랜치 `feature/<Issue 번호>-<작업 내용>`을 만든다(긴급 수정만 `hotfix/*`).
4. 수용 기준으로 테스트를 먼저 쓰고 구현한다.
5. 규칙이 바뀌었으면 requirements·GLOSSARY·ADR을 같은 PR에서 고친다.
6. PR 본문에 `Closes #N`을 적고 `develop`으로 Squash merge한다.

## 실행과 테스트

명령은 [README.md](README.md)의 실행과 테스트 표를 따른다.

## 지킬 것

- 비밀번호, API 키, 토큰을 코드·로그·Git에 남기지 않는다.
- 문서는 한국어로, "~한다 / ~하지 않는다"로 짧게 쓴다.
- 노션은 회의록·일정용이다. 개발 문서를 노션에 쓰거나 노션과 맞추지 않는다.
