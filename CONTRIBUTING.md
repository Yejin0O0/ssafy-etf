# 기여 가이드

이 레포에서 기능을 개발하고 Issue·PR·커밋·리뷰를 하는 방법이다. 프로젝트 소개와 실행 방법은 [README](README.md), 문서 전체 안내는 [docs/README.md](docs/README.md)를 본다.

코드를 쓸 때 보는 규약은 따로 있다.

| 문서 | 내용 |
|---|---|
| [docs/conventions/api.md](docs/conventions/api.md) | API 규약 (URL, 응답, 오류 코드, 명세 작성 방법) |
| [docs/conventions/frontend.md](docs/conventions/frontend.md) | FE 컨벤션 |
| [docs/conventions/backend.md](docs/conventions/backend.md) | BE 컨벤션 |
| [GLOSSARY.md](GLOSSARY.md) | 도메인 용어와 코드 표기 |
| [docs/agents/issue-tracker.md](docs/agents/issue-tracker.md) | `.scratch` 이슈 초안을 GitHub Issue로 올리는 방법 |

## 기능 개발 흐름

 **하나의 기능을 담당자가 FE와 BE에 걸쳐 구현하고, 화면에서 서버까지 연결된 동작을 확인**한다. 기능의 특성에 따라 FE 또는 BE부터 구현할 수 있다.

### 1. 요구사항 확인

- 구현할 기능의 범위와 완료 조건을 확인한다.
- 정상 동작과 주요 예외 상황을 확인한다.
- 요구사항이 불명확하거나 여러 기능에 영향을 주는 결정이 필요하면 팀원과 협의한다.

### 2. 데이터 흐름 및 API 정의

- 화면부터 서버까지 필요한 데이터와 변경 범위를 파악한다.
- API를 추가하거나 변경할 때는 API 규약과 용어집에 맞춰 요청·응답과 오류 처리를 정하고, 구현 PR에서 API 명세에 반영한다.
- ETF 데이터가 필요한 기능은 기준일, 통화, 누락값 등 해당 기능에 필요한 데이터 기준을 확인한다.
- API 규약이나 공통 코드처럼 다른 기능에도 영향을 주는 변경은 팀원과 협의한다.

### 3. 기능 구현

- 합의한 요구사항과 API 명세를 기준으로 FE와 BE를 구현하고 연결한다.
- FE와 BE의 디렉터리 구조, 코드 스타일, 계층별 책임은 각각의 컨벤션을 따른다.
- 필요하면 예시 데이터로 화면이나 로직을 먼저 구현하고, 이후 실제 API와 연결한다.

### 4. 테스트 및 연동 확인

- 이슈의 완료 조건마다 실패하는 테스트를 먼저 쓰고, 통과할 만큼 구현한다(TDD). 테스트로 옮기기 어려운 조건은 PR에 이유와 대신 확인한 방법을 적는다.
- 변경 범위에 맞는 FE·BE 테스트를 작성하고 실행한다.
- 버그를 수정할 때는 재현 테스트를 추가한다. 추가하기 어렵다면 이유와 대신 수행한 확인 방법을 기록한다.
- 화면에서 서버까지 주요 동작과 필요한 오류 상황을 확인한다.
- 조회 화면을 변경할 때는 로딩·오류·빈 상태·성공 상태를 확인한다.

### 5. 리뷰 및 마무리

- 변경한 영역에 필요한 검사와 테스트를 실행하고 결과를 확인한다.
- API 명세와 변경 내용에 영향을 받는 문서를 갱신한다.
- 팀원의 코드 리뷰를 받고 피드백을 반영한 뒤, 아래 완료 기준을 확인한다.

> FE 또는 BE 한쪽만 변경하는 작업은 해당하는 단계만 적용한다. MVP에서는 별도의 E2E 자동화 테스트 도구를 사용하지 않으며, 화면과 서버의 연동은 직접 확인한다.

## Claude Code 명령

위 흐름은 레포에 있는 Claude Code 명령으로 따라갈 수 있다. 명령 파일은 [`.claude/commands/`](.claude/commands/)에 있고, 고칠 때는 이 파일을 고친다.

| 단계 | 명령 | 하는 일 |
| --- | --- | --- |
| 이슈 올리기 | `/issue <초안 경로>` | `.scratch` 초안을 기능 개발 Issue로 올리고 초안을 지운다 |
| 작업 시작 | `/start <Issue 번호>` | 기본 브랜치에서 `feature/<번호>-<작업 내용>`을 만들고, 완료 조건마다 테스트를 짝지은 뒤 TDD로 구현·커밋한다 |
| PR 올리기 | `/pr` | 검사·테스트와 로컬 AI 리뷰를 돌리고, 템플릿대로 `Closes #번호` PR을 올린다 |
| 한 번에 | `/ship <초안 경로>` | 위 세 단계를 이어서 진행한다. 테스트 목록 확인에서만 멈추고 사람의 확인을 받는다 |

명령은 사람 리뷰를 대신하지 않는다. PR을 올린 뒤 팀원 1명에게 리뷰를 요청한다.

### 처음 한 번 할 일

1. `gh auth login`으로 GitHub CLI에 로그인한다.
2. 레포 폴더에서 Claude Code를 열고 폴더 신뢰 창에서 허용한다. [`.claude/settings.json`](.claude/settings.json)이 superpowers 마켓플레이스를 등록한다.
3. 플러그인을 설치한다.
    - `claude plugin install superpowers@superpowers-marketplace --scope project`
    - `claude plugin install code-review@claude-plugins-official --scope project`
    - `claude plugin install pr-review-toolkit@claude-plugins-official --scope project`
4. 커밋 템플릿과 CodeRabbit은 아래 [Template](#template)과 [스킬](#스킬)의 설치 방법을 따른다.

## 완료 기준

기능별 상세 완료 조건은 이슈에 작성하고, 작업을 마치기 전에 해당하는 항목을 확인한다.

- [ ]  이슈에 작성한 완료 조건을 충족했다.
- [ ]  변경한 코드가 FE·BE 컨벤션을 따른다.
- [ ]  관련 테스트와 설정된 검사에 통과했다.
- [ ]  주요 동작과 예외 상황을 확인했다.
- [ ]  FE·BE가 함께 변경된 경우 화면과 서버의 연동을 확인했다.
- [ ]  변경된 API 명세와 관련 문서(requirements·GLOSSARY·ADR)를 갱신했다.
- [ ]  팀원의 코드 리뷰와 필요한 수정을 마쳤다.
- [ ]  PR을 `develop` 브랜치에 병합했다.

## 공통 원칙

- 작업하는 영역의 **FE · BE 컨벤션**을 따른다.
- 비밀번호, API 키, 토큰 등 민감정보를 코드·로그·Git 저장소에 남기지 않는다.
- 요구사항이나 공통 규칙이 불명확하면 임의로 결정하지 않고 팀원과 확인한다.

## API 규약

- API를 추가하거나 변경할 때는 [API 규약](docs/conventions/api.md)과 API 명세(Swagger UI `/swagger-ui.html`, [ADR 0010](docs/adr/0010-code-first-api-spec.md))를 따른다.
- 요청·응답 구조나 오류 코드가 바뀌면 관련 명세를 같은 PR에서 함께 고친다.
- 날짜, 통화, 수익률, 누락값 등 ETF 데이터의 표현은 API 규약과 각 필드의 명세([fields.md](docs/data/fields.md))를 따른다.

## 라벨 종류

Issue/PR의 GitHub Label과 Commit Message의 타입은 아래 공통 분류를 사용합니다. 한 Issue/PR에는 주된 작업 유형 라벨을 1개 지정하는 것을 권장합니다. 제목 작성 형식은 각 작성 규칙 섹션을 참고합니다.

| 라벨 / 커밋 타입 | 사용 시점 |
| --- | --- |
| `feat` | 신규 기능 개발 및 추가 |
| `fix` | 일반 버그·오류 수정 |
| `design` | UI/UX 및 화면 스타일 변경 |
| `refactor` | 기능 변화 없는 코드 구조 개선 |
| `docs` | README, API 명세 등 문서 수정 |
| `test` | 테스트 코드 추가·수정 |
| `chore` | 빌드, 의존성, 설정 등 유지보수 |
| `style` | 코드 포맷, 공백, 세미콜론 등 동작에 영향 없는 수정 |
| `perf` | 성능 최적화 |

## 브랜치 운영

이 프로젝트는 GitFlow를 바탕으로 `main`, `develop`, 작업 브랜치를 사용합니다.
별도의 `release` 브랜치는 두지 않습니다.

| 브랜치 | 역할 | 생성 기준 |
| --- | --- | --- |
| `main` | 배포된 안정 버전 관리 | 상시 유지 |
| `develop` | 저장소 기본 브랜치, 다음 배포를 위한 작업 통합 | 상시 유지 |
| `feature/*` | 기능 개발 | `develop` |
| `hotfix/*` | 운영 중 긴급 수정 | `main` |

### 브랜치 네이밍

```jsx
작업 브랜치는

**<브랜치 종류>/<Issue 번호>-<작업 내용>**

형식으로 작성합니다.
브랜치 종류는 위 표의 `feature`, `hotfix` 두 가지입니다. `develop`에서 만드는 작업은 기능·버그·문서·설정 모두 `feature`, `main`에서 만드는 긴급 수정만 `hotfix`입니다. 작업 유형(feat·fix·docs 등)은 Issue 라벨과 커밋 타입으로 구분합니다.
작업 내용은 영문 소문자로 쓰고, 단어 사이는 하이픈(-)으로 구분합니다.

- 기능 개발 — `feature/12-user-login`
- 운영 중 긴급 수정 — `hotfix/34-login-error`
```

`main`과 `develop`은 고정 이름을 사용합니다. 브랜치 이름의 Issue 번호는 작업을 알아보기 위한 표기이며, GitHub의 Issue 연결은 별도로 설정합니다.

### 일반 작업 흐름

1. 작업할 내용을 Issue로 등록합니다.
2. Issue에 연결할 작업 브랜치를 `develop`에서 생성합니다. 예시는 `feature/12-login`입니다.
3. 작업하고 커밋한 뒤 원격 저장소에 push합니다.
4. 기본 브랜치인 `develop`을 대상으로 Pull Request를 작성하고, 본문에 `Closes #12`처럼 관련 Issue의 종료 키워드를 작성합니다.
5. 리뷰와 테스트를 거쳐 `develop`에 병합하면 해당 Issue가 자동 종료됩니다.
6. 작업이 끝난 브랜치를 정리합니다.

Issue에서 브랜치를 생성할 때 기준 브랜치가 `develop`인지 확인합니다. 브랜치 이름에 Issue 번호를 넣는 것과 GitHub에서 Issue를 연결하는 것은 별개입니다.

### 배포와 긴급 수정

- 배포할 변경 사항은 `develop`에서 검증한 뒤 `main`에 반영합니다. 배포 승인, 태그와 실제 배포 절차는 팀에서 정합니다.
- 운영 중 긴급 수정은 `main`에서 `hotfix/*` 브랜치를 만들어 처리합니다. 수정 내용을 `main`과 `develop`에 모두 반영합니다.

## Issue와 Pull Request

### Issue 작성

**Issue 제목 형식:** `[Type] 작업 내용`

- `[Feat] 로그인 기능 구현`
- `[Fix] 로그인 오류 수정`

Type은 상단 라벨 종류를 참고하며, 제목에는 첫 글자를 대문자로 표기합니다. Issue 템플릿은 `기능 개발`과 `일반 이슈` 두 종류로 운영합니다. 기능 개발 템플릿은 `feat` 라벨을 자동 지정하고, 일반 이슈 템플릿에서는 작업 내용에 따라 적절한 라벨과 제목의 Type을 직접 선택합니다. 작성자를 담당자(Assignee)로 지정합니다.

#### 기능 개발 Issue 작성 예시

**제목:** `[Feat] 로그인 기능 구현` / **라벨:** `feat`

```markdown
## 📌 작업 배경 및 목표
사용자가 이메일과 비밀번호로 로그인할 수 있도록 인증 화면을 구현합니다.

## ✅ 작업 내용
- [ ] 로그인 UI 구현
- [ ] 입력값 검증
- [ ] 로그인 API 연동

## 🎯 완료 조건
- [ ] 정상 로그인 시 메인 페이지로 이동한다.
- [ ] 로그인 실패 시 오류 메시지가 표시된다.

## 📎 참고 자료 (선택)
- Figma: (링크)
```

#### 일반 이슈 작성 예시

**제목:** `[Fix] 로그인 실패 시 로딩 상태 유지 오류 수정` / **라벨:** `fix`

```markdown
## 📌 이슈 내용
틀린 비밀번호를 입력하면 로그인 버튼이 계속 로딩 상태로 남습니다.

## 🛠️ 작업 내용
- [ ] 오류 발생 시 로딩 상태 초기화
- [ ] 로그인 실패 안내 메시지 표시

## 🎯 완료 조건
- [ ] 오류 발생 시 버튼을 다시 누를 수 있다.
- [ ] 로그인 실패 시 사용자에게 오류 메시지가 표시된다.

## 📎 참고 자료 (선택)
- 오류 화면 캡처 첨부 (더미 DB 화면)
```

### Pull Request 작성과 리뷰

**PR 제목 형식:** `[Type] 작업 내용 (#Issue번호)`

- `[Feat] 로그인 기능 구현 (#12)`
- `[Fix] 로그인 오류 수정 (#34)`

PR 제목은 위 형식으로 직접 작성합니다. GitHub의 PR 본문 템플릿은 제목을 자동 설정하지 않습니다. 제목의 Issue 번호는 식별용이며, 자동 종료는 PR 본문의 `Closes #12`처럼 종료 키워드로 연결해야 합니다.

저장소의 기본 브랜치는 `develop`입니다.

PR의 base가 `develop`인지 확인하고 변경 내용, 관련 Issue, 테스트 결과를 작성합니다. 리뷰 중 수정 사항은 같은 작업 브랜치에 커밋하고 push하면 기존 PR에 반영됩니다.

PR은 **Squash and merge** 방식으로 병합합니다. PR의 여러 커밋을 대상 브랜치에 하나의 새 커밋으로 반영합니다.

`develop` 대상 PR 본문에 `Closes #12`처럼 종료 키워드와 Issue 번호를 작성하면 PR을 병합할 때 해당 Issue가 자동 종료됩니다. 여러 Issue를 종료할 때는 각각 `Closes #12, Closes #13`처럼 작성합니다. 단순히 `#12`를 참조하는 것만으로는 자동 종료되지 않습니다. [GitHub Docs](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/linking-a-pull-request-to-an-issue)

#### PR 작성 예시

**제목:** `[Feat] 로그인 기능 구현 (#12)` / **base:** `develop`

```markdown
## 🔗 관련 Issue
Closes #12

## 📌 작업 개요
로그인 화면을 구현하고 인증 API를 연동했습니다.

## 🛠️ 주요 변경 사항
- 로그인 폼과 입력값 검증 추가
- 인증 API 연동
- 로그인 실패 시 안내 메시지 표시

## 🔌 API 변경 (API를 추가·변경한 경우만, 아니면 이 섹션을 지워주세요)
- POST /api/v1/auth/login — 로그인 (신규)

- [x] URL·메서드·상태 코드·오류 코드가 API 규약을 따른다.
- [x] null·비율·날짜 표현이 API 규약 4번을 따른다.
- [x] 기존 필드의 뜻을 바꾸지 않았다. (뜻이 바뀌면 새 필드를 만든다)
- [x] `schema.d.ts`를 다시 생성했고, 깨진 사용처를 같은 PR에서 고쳤다.

## 🧪 테스트
- [x] 변경한 기능을 직접 확인했다.
- [x] 관련 기존 기능에 문제가 없는지 확인했다.
- [ ] 자동 테스트가 있다면 통과했다.

### 테스트 방법 및 결과
정상 계정 로그인 성공 및 잘못된 비밀번호 입력 시 오류 메시지 노출을 확인했습니다. 자동 테스트는 아직 구성되지 않았습니다.

## 📸 스크린샷 (선택)
- (로그인 화면 캡처 첨부, 더미 DB 화면)

## 💬 리뷰 요청 사항 (선택)
오류 처리 방식에 대한 의견 부탁드립니다.

## ✅ 최종 체크리스트
- [x] 하나의 목적에 집중한 PR이다.
- [x] 관련 Issue를 연결했다.
- [x] 기능 규칙이 바뀌었다면 requirements·GLOSSARY·ADR을 이 PR에서 함께 고쳤다. (해당 없으면 체크)
- [x] 디버깅 로그 및 불필요한 코드를 제거했다.
- [x] 대상 브랜치를 확인했다. (일반 작업: develop)
- [x] 300줄 이상 변경했다면 분리하기 어려운 이유를 설명했다.
```

#### PR 작성 규칙

1. **하나의 PR에는 하나의 목적을 담습니다.**
기능 추가와 관련 없는 리팩터링은 가능하면 별도의 PR로 분리합니다.
2. **리뷰에 필요한 맥락을 남깁니다.**
해결하려는 문제, 변경 방법, 테스트 결과와 특히 리뷰받고 싶은 부분을 작성합니다. 화면이 변경된 경우 필요하면 캡처를 첨부합니다. 캡처는 아래 [스크린샷과 데이터](#스크린샷과-데이터) 규칙을 따릅니다.
3. **리뷰 분량을 작게 유지합니다.**
삭제를 포함해 300줄 미만을 목표로 합니다. 분리가 어렵다면 PR에 이유를 설명합니다. 이 목표는 우아한형제들 기술블로그의 사례를 참고했습니다. [우아한형제들 기술블로그](https://techblog.woowahan.com/7152/)

#### PR 승인과 테스트 기준

- PR 작성자가 아닌 다른 팀원 1명이 리뷰하고 승인합니다.
- 다른 도메인의 코드를 함께 고쳤다면, 그 도메인 담당자를 리뷰어로 지정해 승인받습니다.
- PR 작성자가 변경한 기능이 의도대로 동작하는지 확인합니다.
- 자동 테스트가 있다면 통과한 뒤 병합합니다.

## 스크린샷과 데이터

KRX와 ETFro(KG제로인) 데이터는 지정된 인원에게 하는 비공개 시연에만 쓸 수 있다. 외부에 게시하거나 제3자에게 제공할 수 없고, 원 데이터로 계산한 값도 같다([data/sources.md](docs/data/sources.md)의 이용 범위). GitHub에 올린 이미지는 레포 공개 여부가 바뀌거나 링크가 퍼지면 지정된 인원 밖으로 나갈 수 있고, 지우기도 어렵다.

- Issue·PR·문서에 올리는 스크린샷은 **`dummy` 프로필(더미 DB)로 띄운 화면만** 쓴다. (예: "테스트 ETF 01", 종가 10,000) 띄우는 방법은 [로컬 DB 구축](docs/conventions/local-db.md) 10절, 이유는 [ADR 0031](docs/adr/0031-separate-dummy-db.md)을 본다.
- 실제 데이터를 적재한 운영 DB(`etf`, `local` 프로필) 화면은 찍어 올리지 않는다.
- KRX·ETFro 실제 데이터가 보이는 화면은 GitHub에 올리지 않는다. 실제 데이터 화면은 팀 내부 채널이나 시연 자리에서만 보여 준다.
- 더미 DB 화면이라도 실제 종목명·종목코드·수치가 섞여 있으면 올리지 않는다.
- 이미 올렸다면 바로 지우고 팀에 알린다.

화면이 아니어도 같다. 실제 API 요청으로 받은 KRX·ETFro 응답 내용(시세·보수·구성종목과 비중·분배금 같은 수치, 응답 원문)은 코드·Git·GitHub 어디에도 남기지 않는다. 배치를 만들 때 특히 지킨다. 공개된 종목명·종목코드를 문서·Issue에서 설명 예시로 쓰는 것(예: 문서의 KODEX 200)은 이 규칙의 대상이 아니다. 스크린샷은 위 규칙대로 실제 종목명·종목코드도 섞지 않는다.

- 코드: 테스트·픽스처·주석·예시·기본값에는 가짜 값만 쓴다. 실제 응답을 녹화하거나 저장한 파일(JSON·SQL·CSV 등)을 커밋하지 않는다. 형식이 필요하면 [data/fields.md](docs/data/fields.md)처럼 형식만 맞춘 가짜 값을 쓴다.
- Issue·PR·리뷰: 본문, 댓글, 리뷰 답글, 커밋 메시지에 API로 받은 실제 수치와 응답 내용을 적지 않는다. 로그나 쿼리 결과를 붙일 때는 실제 값을 가리거나 건수처럼 값이 드러나지 않는 형태로 바꾼다.
- AI 리뷰: 실제 데이터가 담긴 로그·DB 내용을 AI 리뷰 도구에 넣지 않는다.

## Commit Message 규칙

### 커밋 제목 형식

`type: 작업 내용`

- `feat: 로그인 API 연동`
- `fix: 로그인 오류 메시지 수정`
- `refactor: 인증 로직 분리`

커밋 타입은 상단 라벨 종류의 타입을 사용하며, 영문 소문자로 작성합니다. 제목은 변경 사항을 간결하고 구체적으로 설명합니다. 추가 맥락이 필요한 경우 제목 아래 본문에 이유와 변경 내용을 작성합니다.

하나의 커밋에는 가능한 한 하나의 논리적 변경을 담습니다. 이 프로젝트는 PR을 `Squash and merge`하므로 병합 시 최종 커밋 제목도 같은 규칙을 따릅니다.

#### 커밋 작성 예시

```text
feat: 로그인 API 연동

인증 성공 시 토큰을 저장하고 메인 페이지로 이동하도록 처리
```

## Template

### 저장소 파일 구조

```text
.claude/
├── settings.json        # 팀 공용 플러그인
└── commands/            # /issue, /start, /pr, /ship
    ├── issue.md
    ├── start.md
    ├── pr.md
    └── ship.md
.github/
├── ISSUE_TEMPLATE/
│   ├── feature.md
│   └── issue.md
├── workflows/
│   ├── docs-check.yml
│   └── mm-notify.yml
├── pull_request_template.md
└── commit_template.txt
```

GitHub Issue/PR 템플릿은 위 경로에 있어 작성 화면에서 바로 쓸 수 있습니다. 커밋 템플릿은 GitHub가 자동으로 읽는 파일이 아니므로 개발자별 Git 설정이 필요합니다.

### Commit Message 템플릿

[`.github/commit_template.txt`](.github/commit_template.txt)에 있다. 고칠 때는 이 파일을 고친다.

설정 (팀원별 저장소에서 1회 실행):

```bash
git config --local commit.template .github/commit_template.txt
```

### Issue 템플릿 — 기능 개발

[`.github/ISSUE_TEMPLATE/feature.md`](.github/ISSUE_TEMPLATE/feature.md)에 있다. 고칠 때는 이 파일을 고친다.

### Issue 템플릿 — 일반 이슈

[`.github/ISSUE_TEMPLATE/issue.md`](.github/ISSUE_TEMPLATE/issue.md)에 있다. 고칠 때는 이 파일을 고친다.

### Pull Request 템플릿

[`.github/pull_request_template.md`](.github/pull_request_template.md)에 있다. 고칠 때는 이 파일을 고친다.

**참고:** PR 생성 후 리뷰어 1명의 승인을 받고, 테스트를 확인한 뒤 `Squash and merge` 합니다. 긴급 수정은 `main`과 `develop` 양쪽에 반영합니다.

## 코드 리뷰

### 리뷰 규칙

1. **기능과 오류 가능성을 먼저 확인합니다.**
요구사항 충족 여부, 예외 처리와 테스트를 살펴본 뒤 설계와 가독성을 확인합니다.
2. **의견에는 이유를 함께 적습니다.**
작성 의도가 궁금하면 질문하고, 문제가 명확하면 발생 상황과 영향을 구체적으로 설명합니다. [카카오 기술블로그](https://tech.kakao.com/posts/498)
3. **댓글에 중요도를 표시합니다.**
아래 세 단계는 팀에서 사용할 초기 제안입니다. 우아한형제들 글의 P1~P3와 단계 정의가 다르므로 팀에서 의미를 합의합니다. [우아한형제들 기술블로그](https://techblog.woowahan.com/7152/)
4. **작성자는 리뷰 댓글에 응답합니다.**
수정했다면 바꾼 내용을, 다르게 판단했다면 그 이유를 남깁니다.
5. **리뷰어는 좋은 구현도 구체적으로 언급합니다.**
6. **개선 방향을 함께 찾습니다.**
작성자가 스스로 선택할 수 있도록 문제와 참고할 만한 방향을 제시하고, 답을 정해 주어야 할 상황인지 함께 판단합니다.
7. **변경한 부분과 전체 흐름을 함께 살펴봅니다.**
주변 코드와 프로젝트의 기존 규칙을 확인하고, 일관성이 필요한 이유와 영향을 설명합니다.
8. **작성 의도를 먼저 묻고 함께 논의합니다.**
설계의 배경을 확인하고, 개선이 필요하다면 근거를 나누며 방향을 결정합니다.
9. **취향과 근거가 있는 개선 의견을 구분합니다.**
가독성이나 성능에 영향을 주는 이유를 설명하고, 개인 선호에 가까운 의견은 선택적으로 제안합니다.

>
> 위 리뷰 원칙은 [카카오 기술블로그](https://tech.kakao.com/posts/498)의 리뷰어 가이드를 참고해 팀에 맞게 정리했습니다.
>

#### 댓글 중요도

| 표시 | 의미 | 병합 | 작성자 응답 (1일 이내) |
| --- | --- | --- | --- |
| **P1** | 병합 전 해결이 필요한 문제 | 해결해야 병합 | 수정하거나 수정하지 않는 이유를 남김 |
| **P2** | 논의하거나 개선을 적극 고려할 사항 | 리뷰어와 합의하면 병합 (지금 고치지 않아도 됨) | 이번 PR 반영 / 별도 Issue / 미반영(이유) 중 하나로 답함 |
| **P3** | 선택적으로 반영할 의견 | 병합에 영향 없음 | 반영 여부만 짧게 남김 (👍 등) |

>
> 응답 기한은 모두 1일입니다. 등급은 병합을 막는지로 구분합니다.
>

#### 리뷰 응답 시간

- 리뷰어는 리뷰 요청을 받은 뒤 1일 안에 리뷰합니다.
- 다시 리뷰를 요청받으면 P1 수정 사항부터 확인합니다.
- P1 해결 여부는 의견을 남긴 리뷰어가 확인하고 Resolve합니다.

#### 실제 예시

>
> P1 · API 호출이 실패했을 때 빈 목록을 반환하면 조회 결과가 없는 경우와 구분하기 어려워요. 오류 응답을 전달할 수 있을까요?
>

>
> P2 · 여러 API에서 같은 오류 처리 코드가 반복되고 있어요. 공통 함수로 분리하면 변경할 때 누락을 줄일 수 있을 것 같은데, 어떻게 생각하시나요?
>

>
> P3 · 이 변수명을 userCount로 바꾸면 의미가 더 바로 보일 것 같아요. 현재 이름도 이해할 수 있으니 선택적으로 반영해 주세요.
>

>
> 표시 없이 · 오류 응답을 별도 타입으로 구분해 호출하는 쪽에서 처리 흐름을 이해하기 쉽네요.
>

### 자동 리뷰

예진(Yejin0O0)에게 리뷰를 요청하면 GitHub Actions([`.github/workflows/review-on-request.yml`](.github/workflows/review-on-request.yml))가 위 규칙으로 리뷰를 쓰고 예진 계정으로 게시한다.

- 승인과 변경 요청은 AI가 리뷰 결과로 정하고, 리뷰 본문 첫 줄에 근거를 적는다. P1이 있으면 게시 전 검사([`.github/scripts/post_review.py`](.github/scripts/post_review.py))가 승인을 변경 요청으로 바꾼다.
- 같은 PR에 다시 요청하면 그때 head 기준으로 다시 리뷰한다. 게시 직전에 head가 바뀌었으면 올리지 않는다.
- fork PR은 리뷰하지 않는다.
- PR 브랜치의 코드는 실행하지 않는다. 워크플로와 게시 스크립트는 develop 것이 돌고, 리뷰 작성과 게시는 다른 러너에서 리뷰 JSON만 주고받는다. 그래서 게시 스크립트를 바꾼 PR은 머지된 뒤부터 반영된다.
- 게시 스크립트 테스트: `python3 -m unittest discover -s .github/scripts`

### 병합 기준

- P1 의견을 모두 해결합니다.
- 승인은 위 [PR 승인과 테스트 기준](#pr-승인과-테스트-기준)을 따릅니다.
- 자동 테스트가 있다면 통과합니다.
- P2 의견은 리뷰어와 반영 여부를 합의한 뒤 병합합니다.

### 스킬

AI 리뷰는 PR을 올리기 전에 작성자가 로컬에서 돌립니다. 사람 리뷰를 대신하지 않고, 승인 수에도 포함하지 않습니다.

| 언제 | 도구 | 실행 |
| --- | --- | --- |
| 모든 PR | code-review (Claude 공식) | `/code-review` |
| 모든 PR | CodeRabbit | `/coderabbit:code-review` |
| 예외 처리가 핵심인 PR | pr-review-toolkit의 silent-failure-hunter | "에러 처리 리뷰해줘" |

#### 설치 (1회)

1. Claude Code에서 플러그인을 설치합니다.
    - `/plugin install code-review@claude-plugins-official`
    - `/plugin install pr-review-toolkit@claude-plugins-official`
2. CodeRabbit CLI를 설치합니다. **Claude Code를 실행하는 환경(PowerShell 또는 WSL)과 같은 곳에 설치합니다.**
    - macOS·Linux·WSL: `curl -fsSL https://cli.coderabbit.ai/install.sh | sh`
    - Windows PowerShell: `irm https://cli.coderabbit.ai/install.ps1 | iex`
    - 설치 후 `coderabbit` 명령이 안 잡히면 터미널을 새로 엽니다.
3. `coderabbit auth login`으로 로그인합니다.
4. Claude Code에서 `/plugin install coderabbit`을 실행합니다.

#### 사용 규칙

- AI가 지적한 내용을 그대로 따를 필요는 없고, 작성자가 판단해서 처리합니다.
- PR 본문 '리뷰 요청 사항'에 결과를 한 줄 남깁니다.
예: `AI 리뷰: code-review 2건 수정 / CodeRabbit 1건 보류(이유)`
- CodeRabbit 사용 제한에 걸리면 PR 직전 1회만 실행합니다.

#### 왜 이 도구를 골랐나

- **code-review (Claude 공식)**: 프로젝트의 [CLAUDE.md](CLAUDE.md)를 기준으로 검사해서 팀 컨벤션이 그대로 리뷰 기준이 됩니다. 신뢰도 80점 이상인 문제만 보여줘서 AI 리뷰가 너무 많아지지 않습니다.
- **CodeRabbit**: Claude가 아닌 다른 엔진이 리뷰합니다. 코드를 Claude Code로 작성하는 만큼, 같은 모델이 작성과 리뷰를 모두 맡지 않도록 세컨드 오피니언으로 둡니다.
- **silent-failure-hunter**: 오류를 빈 값이나 0으로 삼키는 문제를 집중해서 찾습니다. "미확인 값을 0으로 처리하지 않는다"는 데이터 표시 원칙과 직접 연결되어 예외 처리가 핵심인 PR에만 사용합니다.

##### 검토했지만 제외한 도구

| 도구 | 제외 이유 |
| --- | --- |
| pr-review-toolkit 나머지 에이전트 | code-review와 역할이 겹침 |
| GitHub Copilot code review | 팀에 Copilot 플랜 없음 |
| Gemini Code Assist | 무료 버전이 2026년 7월 종료됨 |
| CodeRabbit PR 자동 리뷰 / Greptile / Qodo | private 저장소에서는 유료 |
| claude-code-action (GitHub Action) | API 키 비용 발생 |

## 문서 작성 원칙

### 관리 방식

- **공통 규약** : FE·BE가 반드시 똑같이 지키는 약속
- **공통 원칙** : 방향만 공통으로 정하고, 세부 방식은 FE·BE가 각자 정함

- 문장은 "~한다 / ~하지 않는다"로 짧게 쓰고, 헷갈리는 규칙에는 예시 코드를 붙인다
- 도구가 강제하는 규칙은 풀어 쓰지 않고 실행 명령만 적는다
- 세 문서를 합쳐 몇백 줄 안쪽으로 유지하고, 넘치면 세부 내용은 링크로 뺀다
- 이유를 남겨야 하는 결정은 결정 기록에 따로 적고 링크만 건다

## 문서 검사

마크다운 파일을 바꾼 PR에서는 GitHub Actions([`.github/workflows/docs-check.yml`](.github/workflows/docs-check.yml))가 두 가지를 검사한다.

| 검사 | 도구 | 설정 |
|---|---|---|
| 레포 안 파일 링크가 깨지지 않았는지 | lychee | [`lychee.toml`](lychee.toml) |
| 마크다운 형식 | markdownlint-cli2 | [`.markdownlint-cli2.jsonc`](.markdownlint-cli2.jsonc) |

- 외부 링크(https://…)는 검사하지 않는다. 외부 사이트 사정으로 실패하는 일이 잦기 때문이다.
- 파일을 옮기거나 지웠으면 그 파일을 가리키는 링크를 같은 PR에서 고친다.
- 형식 규칙을 끄거나 바꿀 때는 설정 파일에 이유를 주석으로 남긴다.
- PR을 올리기 전에 로컬에서 돌려 볼 수 있다: `npx markdownlint-cli2` (링크 검사는 lychee 설치가 필요하다)
