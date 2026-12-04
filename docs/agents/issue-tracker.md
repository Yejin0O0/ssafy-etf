# 이슈 트래커: `.scratch` 초안 → GitHub Issue

작업할 일은 GitHub Issue로 관리한다. 아직 시작하지 않은 일은 `.scratch/` 아래 마크다운 초안으로 두고, 작업을 시작할 때 GitHub Issue로 올린 뒤 초안 파일을 지운다.

- 기능 규칙의 원본은 [requirements/](../requirements/README.md)다. 초안과 이슈는 규칙을 다시 정하지 않고 `MVP-*` ID로 가리킨다.
- 규칙이 바뀌면 requirements(와 필요하면 GLOSSARY·ADR)를 먼저 고치고 초안을 맞춘다.
- 노션에는 올리지 않는다. `index.csv`와 `spec.md`도 만들지 않는다.

## 흐름

1. grill 등으로 정한 내용을 requirements, [GLOSSARY](../../GLOSSARY.md), [ADR](../adr/)에 반영한다.
2. 구현 단위를 `.scratch/<기능>/issues/<NN>-<slug>.md` 초안으로 쓴다.
3. 작업을 시작할 때 GitHub Issue로 올리고 초안 파일을 지운다(같은 PR에서 지워도 된다).
4. 브랜치는 [CONTRIBUTING.md](../../CONTRIBUTING.md)의 `<라벨>/<Issue 번호>-<작업 내용>`을 따른다.
5. 수용 기준으로 테스트를 쓰고 구현한다.
6. PR 본문에 `Closes #N`을 적어 머지 때 이슈가 닫히게 한다.

## 폴더 구조

- 기능 하나당 폴더 하나: `.scratch/<기능>/` (`auth`, `etf-list`, `etf-recommendation`, `etf-search`, `interest-etf` …)
- 초안: `.scratch/<기능>/issues/<NN>-<slug>.md` (01부터 번호, 초안당 파일 1개)
- 번호는 지운 초안의 번호를 다시 쓰지 않는다. `_blocked_by`가 번호를 가리키기 때문이다.

## 초안 파일 형식

```markdown
---
요구사항 ID: "MVP-L01, MVP-L02"
대분류: "ETF 목록"
중분류: "목록 조회"
소분류: "페이지네이션"
기능: "목록 API 페이지네이션"
기능 설명: "사용자 관점의 1~3문장"
제한사항: "입력 제한, 예외 처리. 없으면 없음"
접근권한: "전체 사용자"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: [01]
---

# 목록 API 페이지네이션

## 무엇을 만드는가
## 수용 기준
- [ ] …
## Comments
```

작성 규칙:

- **요구사항 ID**: 관련 requirements ID를 쉼표로 적는다. MVP 범위 밖이면 `없음 (MVP 밖)`.
- **대분류 / 중분류 / 소분류**: GLOSSARY 용어를 쓴다. 같은 기능 폴더 안에서는 같은 대분류를 유지한다.
- **기획범위**: `MVP` 또는 `Next`.
- 값에 쉼표, 콜론, 줄바꿈이 들어가면 큰따옴표로 감싼다.
- 수용 기준은 테스트로 옮길 수 있게 관찰 가능한 결과로 쓴다.
- 논의 기록은 맨 아래 `## Comments`에 날짜와 함께 덧붙인다.

## 상태와 관계

- 초안의 트리아지 상태는 `_status`에 적는다(값은 [triage-labels.md](triage-labels.md)).
- 선행 작업은 `_blocked_by`에 같은 폴더의 초안 번호로 적는다. 선행 초안이 GitHub Issue로 올라가면 `#N`으로 바꾼다.
- `wontfix`로 정한 초안은 지우고, 이유를 ADR에 남긴다(예: [0022](../adr/0022-general-list-no-exclusion.md), [0023](../adr/0023-ai-card-excludes-stale-data.md)).

## GitHub Issue로 올리기

```bash
gh issue create --title "[Feat] <기능>" --label feat --body-file <본문 파일>
```

- 제목과 라벨은 [CONTRIBUTING.md](../../CONTRIBUTING.md)의 Issue 규칙을 따른다.
- 본문은 기능 개발 Issue 템플릿([.github/ISSUE_TEMPLATE](../../.github/ISSUE_TEMPLATE/))에 맞춘다.
  - 작업 배경 및 목표: 요구사항 ID, 기능 설명, 제한사항
  - 작업 내용: 초안의 "무엇을 만드는가"
  - 완료 조건: 초안의 수용 기준
- frontmatter는 본문에 넣지 않는다.
- `_blocked_by`가 있으면 본문 참고 자료에 선행 이슈 `#N`을 적는다.
- 올린 뒤 초안 파일을 지운다.

## 스킬이 "publish to the issue tracker"라고 할 때

`.scratch/<기능>/issues/`에 위 형식으로 초안을 만든다. 사용자가 바로 작업을 시작하겠다고 하면 GitHub Issue로 올린다.

## 스킬이 "fetch the relevant ticket"이라고 할 때

경로가 주어지면 초안 파일을 읽고, `#N`이 주어지면 `gh issue view N`으로 읽는다.

## Wayfinding

`/wayfinder`가 사용한다.

- **Map**: `.scratch/<effort>/map.md` (Notes / Decisions-so-far / Fog 본문)
- **Child**: `.scratch/<effort>/issues/NN-<slug>.md`. frontmatter `_type`에 `research`/`prototype`/`grilling`/`task`, `_status`에 `claimed`/`resolved`.
- **Blocking**: `_blocked_by: [NN, NN]`. 모두 `resolved`이면 진행할 수 있다.
- **Frontier**: 열려 있고, 막혀 있지 않고, 아무도 맡지 않은 파일 중 번호가 가장 작은 것.
- **Claim**: 시작 전에 `_status: claimed`로 바꾼다.
- **Resolve**: `## Answer`에 답을 적고 `_status: resolved`로 바꾼 뒤, `map.md`의 Decisions-so-far에 요점과 링크를 덧붙인다. 결정이 규칙이면 requirements·GLOSSARY·ADR에도 반영한다.
