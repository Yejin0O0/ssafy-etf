# 디자인 시스템 실행 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 목업의 화면 기준을 레포 한 곳(ADR + `docs/design/design-system.md` + Tailwind `@theme` 토큰 초안)에 두어 팀원 모두가 같은 기준으로 구현하게 한다.

**Architecture:** 토큰 값은 `.scratch/design-system/theme.css`에서 먼저 확정하고 대비·색 차이·Tailwind 컴파일을 스크립트로 검증한다. 확정한 파일을 문서의 코드 블록으로 그대로 옮기고, ADR·FE 컨벤션·안내 표에서 문서로 연결한다. 아티팩트와 노션은 사본·링크만 둔다.

**Tech Stack:** Tailwind CSS v4 (`@tailwindcss/cli`로 검증만), Node(검증 스크립트), markdownlint-cli2, lychee

**Spec:** `.scratch/design-system/design.md`

## Global Constraints

- 커밋·푸시·Issue 등록·PR은 예진이 말할 때만 한다. 커밋 메시지에 Co-Authored-By Claude를 넣지 않는다.
- 노션은 쓰기 전에 초안을 보여주고 허락을 받는다. 개발 문서는 노션에 쓰지 않는다.
- 문서는 한국어, "~한다"체, 짧게. `.markdownlint-cli2.jsonc`와 `lychee.toml` 검사를 통과한다.
- 시각 언어는 A안: 흰 바탕, 잉크 `#0e1638`, 블루 `#2433d6`, 둥근 모서리.
- 주 버튼은 잉크 바탕 흰 글자. 블루는 링크·선택됨·진행·포커스에만. 한 화면에 주 버튼 하나.
- 상승 빨강 `#e0362c`, 하락 파랑은 브랜드와 구분되는 새 값. 상승·하락은 부호나 화살표를 함께 붙인다.
- 카드 네이비는 `#14214f` 계열 하나. 화면 너비 기준은 900px 하나. 간격은 Tailwind 기본.
- 목업과 문서가 다르면 문서가 기준이다.
- 컴포넌트 구현 코드와 `frontend/` 생성은 이 계획에 넣지 않는다.

## Review Focus

- 팀원이 `bg-[#2433d6]`처럼 임의 값을 쓴다 → 도구가 막지 못하므로 문서에 찾는 명령(`rg '\[#[0-9a-fA-F]{3,8}\]' frontend/src`)과 PR에서 확인한다는 규칙이 있어야 한다. (Task 3)
- 팀원이 Tailwind 기본 색(`text-gray-500`)을 쓰면 기본 팔레트를 지워서 아무 스타일도 안 나온다 → 오류 없이 조용히 빠지는 동작을 문서에 적어야 한다. (Task 1 검증, Task 3 문서)
- 하락 파랑이 브랜드 블루와 눈으로 구분되지 않는다 → 색 차이 검사. (Task 1)
- 글자 토큰이 흰 바탕에서는 통과하지만 페이지 바탕 `#f5f8ff`나 눌린 표면 `#f1f4fc`에서는 대비가 모자란다 → 세 바탕 모두 검사. (Task 1)
- 문서 코드 블록과 `theme.css`가 서로 달라진다 → 동일성 검사. (Task 3)

---

### Task 1: 토큰 값 확정과 검증

**Files:**

- Create: `.scratch/design-system/theme.css`
- Create: `.scratch/design-system/check/contrast.mjs`
- Create: `.scratch/design-system/check/sample.html`
- Create: `.scratch/design-system/check/input.css`

**Interfaces:**

- Produces: `theme.css`의 `@theme` 블록. 이후 Task가 쓰는 토큰 이름은 아래 표가 전부다.

| 묶음 | 토큰 (`--color-` 생략) | 값 |
| --- | --- | --- |
| 글자 | `ink` `ink-body` `ink-label` `ink-sub` `ink-mute` `ink-faint` | `#0e1638` `#26305c` `#3a4778` `#4b5a95` `#6a76a8` `#9aa3c4` |
| 선 | `line` `line-soft` `line-strong` | `#dde4f6` `#eef1f9` `#c9d3ef` |
| 바탕 | `page` `surface` `sunken` `white` | `#f5f8ff` `#ffffff` `#f1f4fc` `#ffffff` |
| 브랜드 | `brand` `brand-hover` `focus` `brand-soft` `brand-line` | `#2433d6` `#1d29b8` `#2f6bff` `#eaf0ff` `#a9bfff` |
| 카드 | `card` `card-deep` `card-sub` | `#14214f` `#0b1434` `#9fb6ff` |
| 강조·주의 | `accent` `caution` `caution-soft` `caution-line` | `#ff7a1a` `#c2410c` `#fff4ec` `#ffd6bd` |
| 시세 | `up` `down` | `#e0362c` / Step 3에서 정한다 |
| 고정 | `like` `kakao` | `#ff5a5f` `#fee500` |
| 장식 | `tape-peach` `tape-lime` `tape-violet` | `#ffc9a3` `#dcee6b` `#c9b2f6` |

- 글꼴: `--font-sans: "Pretendard Variable", Pretendard, -apple-system, "Apple SD Gothic Neo", "Noto Sans KR", sans-serif`, `--font-mono: "JetBrains Mono", ui-monospace, SFMono-Regular, Menlo, monospace`
- 글자 크기(`--text-*: initial` 후): `12` `13` `14` `15` `16` `18` `20` `24` `30` `44` (px). 클래스는 `text-15`처럼 쓴다. 각 값에 `--line-height`를 붙인다(본문 1.6, 20 이상 1.3).
- 자간: `--tracking-tight: -0.02em`, `--tracking-tighter: -0.04em`
- 모서리(`--radius-*: initial` 후): `sm 6px`(배지) `md 10px`(작은 버튼) `lg 12px`(입력·버튼) `xl 16px`(박스) `2xl 20px`(카드). 칩은 `rounded-full`.
- 그림자: `--shadow-hover: 0 18px 30px -20px rgb(14 22 56 / .4)`, `--shadow-pop: 0 22px 40px -22px rgb(14 22 56 / .35)`, `--shadow-hero: 0 30px 50px -30px rgb(14 22 56 / .6)`
- 모션: `--ease-soft: cubic-bezier(.2,.7,.2,1)`. 시간은 `duration-200/250/400`만.
- 화면 구간(`--breakpoint-*: initial` 후): `--breakpoint-desktop: 56.3125rem` (901px). 900px 이하가 모바일이다.

- [ ] **Step 1: 검증 스크립트를 먼저 쓴다** — `check/contrast.mjs`가 `theme.css`를 읽어 색을 파싱하고 아래를 검사해 실패하면 exit 1.
  - `ink`, `ink-body`, `ink-label`, `ink-sub`, `ink-mute` 각각이 `surface`, `page`, `sunken` 위에서 4.5:1 이상
  - `white` 글자가 `ink`, `brand`, `card` 위에서 4.5:1 이상
  - `caution` 글자가 `caution-soft` 위에서 4.5:1 이상
  - `up`, `down`이 `surface` 위에서 4.5:1 이상
  - `down`과 `brand`의 CIEDE2000 색 차이가 20 이상, `down`과 `focus`도 20 이상
  - `ink-faint`은 검사에서 빼고, 출력에 "장식·비활성 전용"으로 표시한다
- [ ] **Step 2: 실행해서 실패를 확인한다** — Run: `node .scratch/design-system/check/contrast.mjs` / Expected: `down` 값이 없어 FAIL. 다른 항목이 실패하면 그 값을 표 범위 안에서 가장 가까운 통과 값으로 조정하고 조정 내역을 기록한다(`ink-mute`가 `sunken` 위에서 모자랄 수 있다).
- [ ] **Step 3: `theme.css`를 쓰고 `down` 값을 정한다** — 위 Interfaces 값 그대로. `down`은 하락=파랑 관례를 지키되 `brand`보다 하늘색 쪽(색상각 205~215°)에서 Step 1 조건을 통과하는 값으로 고른다.
- [ ] **Step 4: 대비 검사 통과를 확인한다** — Run: `node .scratch/design-system/check/contrast.mjs` / Expected: 전부 PASS, `ink-faint` 안내 한 줄.
- [ ] **Step 5: Tailwind 컴파일 검사를 쓴다** — 먼저 `check/`에 Tailwind를 설치한다: `cd .scratch/design-system/check && npm init -y && npm i -D tailwindcss @tailwindcss/cli`. Tailwind CLI는 `@import "tailwindcss"`를 입력 파일 위치와 그 상위의 `node_modules`에서 찾으므로 `npx -y` 임시 설치로는 풀리지 않는다. `check/input.css`는 `@import "tailwindcss"; @import "../theme.css"; @source "./sample.html";`(v4는 `--content` 옵션이 없고 `@source`로 검사 대상을 정한다). `check/sample.html`에 `bg-brand text-ink text-15 rounded-2xl shadow-hover desktop:text-18 bg-transparent rounded-full` 와 `text-gray-500 bg-blue-500 rounded-3xl`을 넣는다.
- [ ] **Step 6: 컴파일하고 결과를 확인한다** — Run: `cd .scratch/design-system/check && npx @tailwindcss/cli -i input.css -o out.css && for c in bg-brand text-ink text-15 rounded-2xl shadow-hover 'desktop\:text-18' bg-transparent rounded-full; do grep -qF ".$c {" out.css || { echo "MISSING $c"; exit 1; }; done && ! grep -q "text-gray-500\|bg-blue-500\|rounded-3xl" out.css && echo OK` / Expected: `OK`. 클래스마다 선택자(`.bg-brand {` 등)를 따로 확인하므로 하나라도 생성되지 않으면 `MISSING <클래스>`로 실패한다. `.text-ink {`처럼 뒤의 중괄호까지 맞춰 `text-ink-body` 같은 다른 클래스로 통과하지 않게 한다. 기본 팔레트 클래스는 오류 없이 출력에서 빠진다는 점을 Task 3 문서에 적는다.
- [ ] **Step 7: 확인 지점** — 변경 파일은 `.scratch/` 아래뿐인지 `git status`로 본다. 커밋하지 않는다.

### Task 2: ADR 0025

**Files:**

- Create: `docs/adr/0025-tailwind-css-v4.md`
- Modify: `docs/adr/README.md` (목록 표 마지막 행 뒤)

**Interfaces:**

- Consumes: Task 1의 토큰 방식(기본 팔레트 초기화, `@theme`)
- Produces: 링크 대상 `docs/adr/0025-tailwind-css-v4.md`

- [ ] **Step 1: ADR을 템플릿 형식으로 쓴다** — 제목 `# 0025. FE 스타일링 : Tailwind CSS v4 + 디자인 토큰`. 상태 `Proposed`, 날짜 `2026-12-06`, 영역 `FE`, 담당 `윤예진`, 관련 `—`, 참고 `https://tailwindcss.com/docs/theme`. 맥락: 기능을 각자 구현, 기준이 목업에만 있음, 노션 문서 검토에서 디자인 시스템 부재 지적, 팀 구두 결정(2026-12-06). 결정: Tailwind v4 `@theme` 토큰, 기본 팔레트·크기·모서리 초기화, 임의 값 금지, 기준 문서는 `docs/design/design-system.md`. 선택지 표: Tailwind v4(채택) / CSS 변수 + 문서 / JSON 원천 + Style Dictionary — 장단점은 spec 4절 그대로. 결과: 의존성 `tailwindcss`, `@tailwindcss/vite` 추가, 목업 CSS를 유틸리티로 옮기는 비용, 팀원 학습. 다시 검토할 조건: 임의 값이 PR마다 반복되면 lint 도구 도입 검토, 토큰이 화면 요구를 못 따라가면 재검토.
- [ ] **Step 2: 목록에 행을 추가한다** — `| [0025](0025-tailwind-css-v4.md) | FE 스타일링 : Tailwind CSS v4 + 디자인 토큰 | Proposed | FE | 2026-12-06 |`
- [ ] **Step 3: 문서 검사** — Run: `npx -y markdownlint-cli2 docs/adr/0025-tailwind-css-v4.md docs/adr/README.md` / Expected: `0 error(s)`. 링크는 Task 4 끝에서 한 번에 검사한다.

### Task 3: 디자인 시스템 문서

**Files:**

- Create: `docs/design/design-system.md`
- Create: `.scratch/design-system/check/same-block.mjs`

**Interfaces:**

- Consumes: Task 1 `theme.css`와 토큰 표, Task 2 ADR 경로
- Produces: 링크 대상 `docs/design/design-system.md`와 절 제목 `## 토큰`, `## 공통 UI`, `## 지킬 규칙`

- [ ] **Step 1: 동일성 검사를 먼저 쓴다** — `same-block.mjs`는 문서에서 ` ```css ` 블록 하나를 뽑아 `theme.css`와 공백까지 같은지 비교, 다르면 exit 1.
- [ ] **Step 2: 실행해 실패를 확인한다** — Run: `node .scratch/design-system/check/same-block.mjs` / Expected: FAIL(문서 없음).
- [ ] **Step 3: 문서를 쓴다** — 첫 줄 아래에 상태 `[유지]`와 "목업과 다르면 이 문서가 기준이다". 절 순서:
  1. `## 원칙` — A안 한 문단, 노션 「디자인 레퍼런스」 시안 메모("ETF 이질감이 덜함", "너무 쎄다")를 근거로 한 줄 인용
  2. `## 토큰` — Task 1 표(역할 설명 포함)와 `theme.css` 전체를 ` ```css ` 블록 하나로. Tailwind 기본 색·크기·모서리 클래스는 지워져 있어 써도 오류 없이 스타일이 빠진다는 경고
  3. `## 공통 UI` — spec 5.3 항목마다 "언제 쓰나 / 쓰는 토큰 / 하지 말 것" 세 줄. 버튼 항목에 잉크 주 버튼·블루 금지·화면당 하나 규칙, 빈·오류 상태는 FE 컨벤션 7절 링크
  4. `## 캐릭터` — 엿보는 캐릭터(빈 상태·로딩·주요 행동 강조, 한 화면 하나), 도감 01~08(투자 스타일 화면 전용)
  5. `## 지킬 규칙` — spec 5.4 세 줄 + 임의 값 찾는 명령 `rg '\[#[0-9a-fA-F]{3,8}\]|text-\[[0-9]' frontend/src` + 리뷰어가 PR에서 확인한다
  6. `## 바꿀 때` — 토큰 변경은 이 문서와 `frontend/src/shared/styles/theme.css`를 같은 PR에서. 그 파일은 FE 프로젝트 생성 PR에서 이 블록을 옮겨 만든다. 글꼴 파일(Pretendard, JetBrains Mono)도 그때 `frontend/src/assets/fonts/`에 넣는다
- [ ] **Step 4: 검사 통과를 확인한다** — Run: `node .scratch/design-system/check/same-block.mjs && npx -y markdownlint-cli2 docs/design/design-system.md` / Expected: 동일 OK, `0 error(s)`.

### Task 4: 안내 연결

**Files:**

- Modify: `docs/conventions/frontend.md` (끝에 `## 11. 스타일` 추가, 기존 번호는 그대로)
- Modify: `docs/README.md` (설계 표, `design/risk-level.md` 행 다음)
- Modify: `CLAUDE.md` (작업별 표, `FE 코드` 행 다음)

**Interfaces:**

- Consumes: Task 2, Task 3 경로

- [ ] **Step 1: FE 컨벤션 11절** — 다섯 줄 이내: Tailwind v4 사용([ADR 0025]), 색·크기·모서리는 토큰 클래스만, 임의 값 금지, 상승·하락은 부호 함께, 자세한 기준은 [디자인 시스템] 링크. 머리말의 `frontend/CLAUDE.md` 요약 목록에 "토큰 클래스만 쓰기"를 추가한다.
- [ ] **Step 2: `docs/README.md` 행** — `| [design/design-system.md](design/design-system.md) | 유지 | 화면 기준: 토큰, 공통 UI 규칙, 캐릭터 사용 |`
- [ ] **Step 3: `CLAUDE.md` 행** — `| 화면·스타일 | [docs/design/design-system.md](docs/design/design-system.md), [ADR 0025](docs/adr/0025-tailwind-css-v4.md) |`
- [ ] **Step 4: 전체 문서 검사** — Run: `npx -y markdownlint-cli2` / Expected: `0 error(s)`. 링크는 `lychee --config lychee.toml --no-progress "./**/*.md"`로 검사하고, lychee가 설치돼 있지 않으면 Task 2~4에서 추가한 상대 링크마다 대상 파일이 있는지 `ls`로 확인한다(최종 확인은 PR의 Docs check). Expected: 링크 실패 0.
- [ ] **Step 5: 확인 지점** — `git status`로 변경 파일이 Task 2~4 목록과 `.scratch/` 뿐인지 확인한다. 커밋하지 않는다.

### Task 5: 디자인 시스템 아티팩트 사본

**Files:** 레포 밖 (계정의 Design System 타입)

**Interfaces:**

- Consumes: Task 3 문서와 Task 1 토큰

- [ ] **Step 1:** Design System 타입으로 아티팩트를 만들고, 타입 지침대로 README에 "원본은 레포 `docs/design/design-system.md`, 다르면 레포가 기준"을 맨 위에 적는다. 토큰 값은 `theme.css`에서 그대로 옮긴다.
- [ ] **Step 2: 확인** — 아티팩트 파일 목록과 토큰 값이 `theme.css`와 같은지 대조한다. 공유 범위는 바꾸지 않는다(비공개로 둔다).

### Task 6: 노션 회의록 한 줄 (허락 후)

- [ ] **Step 1:** 회의록 DB에 넣을 문장 초안을 예진에게 보여준다: "FE 스타일링은 Tailwind CSS v4로 결정(2026-12-06 구두). 기준 문서와 ADR은 레포 `docs/design/design-system.md`, `docs/adr/0025`." 어느 회의록 행에 넣을지도 묻는다.
- [ ] **Step 2:** 예진이 허락한 경우에만 그 행에 쓴다.

### Task 7: 올리기 (예진 지시 후에만)

- [ ] **Step 1:** 예진이 말하면 `.scratch/design-system/design.md`를 `docs/agents/issue-tracker.md` 흐름대로 GitHub Issue(일반 이슈 템플릿, 라벨 `docs`)로 올리고 번호 N을 받는다.
- [ ] **Step 2:** `develop`에서 `docs/N-design-system` 브랜치, Task 2~4 파일만 커밋(Co-Authored-By 없음), PR 본문에 `Closes #N`. `.scratch/design-system/`은 초안이므로 PR에서 지운다.
- [ ] **Step 3:** PR의 Docs check(링크·형식) 통과를 확인한다. ADR은 팀원 전원 확인 후 Accepted로 바꾼다.
