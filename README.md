# ETF 시작 가이드

ETF에 처음 투자하는 사람도 ETF를 쉽게 이해하고 투자에 필요한 정보를 얻을 수 있도록 돕는 서비스다. 투자자가 자신의 상황에 맞는 투자 판단을 할 수 있도록 안내한다.

- 투자 성향 테스트로 내 성향과 위험 한도를 알고, AI 추천 카드로 맞는 ETF를 본다.
- 전체 ETF 목록을 검색하고 정렬하고, 상세 정보와 관심 ETF로 비교한다.
- 서비스 배경과 MVP 범위는 [docs/product/overview.md](docs/product/overview.md)를 본다.

## 기술 구성

Vue 3 + Pinia + TanStack Query / Spring Boot + MyBatis / MySQL / Nginx + docker compose.
자세한 내용은 [docs/design/architecture.md](docs/design/architecture.md)에 있다.

## 폴더 구조

```text
.
├── frontend/      Vue 화면과 FE 코드
├── backend/       Spring Boot API와 BE 코드
├── docs/          개발 문서 (안내: docs/README.md)
├── .scratch/      아직 시작하지 않은 이슈 초안
├── .github/       Issue·PR 템플릿, 워크플로
├── GLOSSARY.md    도메인 용어
├── CONTRIBUTING.md 개발 흐름, Git·PR·리뷰 규칙
└── CLAUDE.md      에이전트 작업 안내
```

FE와 BE를 한 저장소에서 관리하는 모노레포다. FE의 세부 구조는 [frontend.md](docs/conventions/frontend.md), BE의 패키지 구조는 [backend.md](docs/conventions/backend.md)를 따른다.

## 실행과 테스트

FE와 BE를 각각 별도 터미널에서 실행한다. FE는 `/api` 요청을 Vite 프록시로 BE(`localhost:8080`)에 넘긴다.

BE를 처음 실행하기 전에 [로컬 DB 구축](docs/conventions/local-db.md)대로 MySQL 8.4에 `etf` 데이터베이스·계정을 만들고 `backend/.env`를 작성한다.

| 작업 | 위치 | macOS / Linux | Windows PowerShell |
| --- | --- | --- | --- |
| FE 의존성 설치 | `frontend/` | `npm ci` | `npm ci` |
| FE 개발 서버 | `frontend/` | `npm run dev` | `npm run dev` |
| BE 서버 | `backend/` | `./mvnw spring-boot:run` | `.\mvnw.cmd spring-boot:run` |
| FE 테스트 (1회) | `frontend/` | `npm run test:unit -- --run` | `npm run test:unit -- --run` |
| FE Storybook | `frontend/` | `npm run storybook` | `npm run storybook` |
| BE 테스트 | `backend/` | `./mvnw test` | `.\mvnw.cmd test` |
| BE 전체 검사 (CI와 같다) | `backend/` | `./mvnw verify` | `.\mvnw.cmd verify` |
| FE API 타입 생성 (BE 실행 중) | `frontend/` | `npm run gen:api` | `npm run gen:api` |

- 전체 테스트는 FE와 BE 테스트를 각각 실행한다. 통합 실행 스크립트는 아직 정하지 않았다.
- 더 많은 명령은 [frontend/CLAUDE.md](frontend/CLAUDE.md)와 [backend/CLAUDE.md](backend/CLAUDE.md)에 있다.
- API 명세는 BE 서버를 띄운 뒤 Swagger UI(`/swagger-ui.html`)에서 본다.

## 문서

| 문서 | 내용 |
|---|---|
| [CONTRIBUTING.md](CONTRIBUTING.md) | 기능 개발 흐름, 완료 기준, 라벨·브랜치·Issue·PR·커밋, 코드 리뷰 |
| [docs/README.md](docs/README.md) | 요구사항, 결정 기록, 설계, 데이터, 컨벤션 문서 안내 |
| [GLOSSARY.md](GLOSSARY.md) | 도메인 용어와 코드 표기 |
