---
요구사항 ID: "—"
대분류: "공통"
중분류: "디자인 시스템"
소분류: "토큰 반영"
기능: "디자인 토큰을 레포에 반영"
기능 설명: "`.scratch/design-system/`의 A안 토큰(잉크 네이비·블루·흰 바탕·둥근 모서리)을 FE 레포와 docs/design/design-system.md에 정식 반영한다. 홈·헤더·캐러셀 UI 이슈(01·02·04·06)의 선행 전제."
제한사항: "Tailwind v4 `@theme` 블록. Tailwind 기본 팔레트는 지워서 임의 색 사용을 차단. .scratch/design-system/의 plan.md Task 1~3 가이드 따라 토큰 값 확정·검증·문서화. 컴포넌트 구현은 이 이슈 범위 아님(01·02·04가 담당)."
접근권한: "비회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 디자인 토큰을 레포에 반영

> 전제: `.scratch/design-system/`의 A안(잉크 네이비 `#0e1638`, 블루 `#2433d6`, 흰 바탕 `#f5f8ff`, 둥근 모서리) 그대로 사용. ADR 0025(Tailwind v4)·0026(Storybook) 참고.

## 무엇을 만드는가

### FE

- `.scratch/design-system/theme.css`의 `@theme` 블록을 `frontend/src/assets/theme.css`(또는 `main.css`)로 옮기고 `main.ts`에서 import
- Tailwind 기본 팔레트 비활성화 (`@theme`에서 `--color-*: initial`)
- Pretendard Variable·JetBrains Mono 글꼴 설정 (`@fontsource-variable/jetbrains-mono`, `pretendard` 패키지 활용 — 이미 `package.json`에 있음)
- 디자인 토큰 색·글꼴·radius·간격이 **임의 색**(`bg-[#2433d6]` 같은 것)을 쓰지 않고도 Tailwind 유틸리티로 적용 가능한 상태

### 문서

- `docs/design/design-system.md` — 토큰 표(색·글자·선·radius·간격) 추가. `.scratch/design-system/plan.md` Task 3 참고
- 금지 사항: 팀원이 임의 색(`bg-[#...]`)·기본 팔레트(`text-gray-500`) 사용하지 않도록 PR 체크 안내
- 변경 근거: ADR 0025(Tailwind v4) 상태 확인 — 아직 `Proposed`면 `Accepted`로 승격 + `docs/adr/README.md` 반영. 이미 `Accepted`면 참조만

### 정리

- `.scratch/design-system/` 아래 참고 파일(design.md, plan.md, theme.css, check/*) 삭제 (토큰이 정식 반영됐으므로 CLAUDE.md "`.scratch` 초안을 지운다" 관례)

## 수용 기준

- [ ] `frontend/src/assets/theme.css`에 `@theme` 블록이 있고 `main.ts`에서 로드
- [ ] Tailwind 기본 팔레트가 비활성화되어 `text-gray-500` 등을 쓰면 색이 안 적용
- [ ] Pretendard·JetBrains Mono 글꼴이 적용됨
- [ ] 홈·헤더 등 다른 이슈의 UI 코드에서 토큰 기반 유틸리티(`bg-brand`, `text-ink-body` 등)로 색·글꼴을 참조할 수 있음
- [ ] `docs/design/design-system.md`에 토큰 표가 있고 ADR 0025에서 참조
- [ ] ADR 0025 상태 확인 완료 (Proposed면 Accepted 승격 + `docs/adr/README.md` 반영, 이미 Accepted면 생략)
- [ ] `.scratch/design-system/` 참고 파일 삭제

## 시나리오

### 시나리오 A — 토큰 사용

**Given** FE 개발자가 새 컴포넌트에서 `class="bg-brand text-white"`를 쓴다
**When** 빌드한다
**Then** 블루 `#2433d6` 바탕에 흰 글자가 렌더링된다 (`bg-brand`가 토큰에 매칭)

### 시나리오 B — 기본 팔레트 차단

**Given** 누군가 `class="text-gray-500"`을 쓴다
**When** 브라우저에서 본다
**Then** 글자색이 적용되지 않는다(기본 팔레트 비활성화). 코드 리뷰에서 이를 발견하면 토큰으로 교체한다

## 범위 밖

- 홈·헤더·캐러셀 등 실제 UI 컴포넌트 구현 — 01·02·04에서
- Storybook 공통 컴포넌트 카탈로그 (ADR 0026) — 별도 이슈
- 임의 색 사용을 자동 차단하는 ESLint 규칙 — 후속 iteration
- 대비(contrast) 자동 검사 스크립트 — plan.md Task 1의 검증은 로컬 1회로 충분

## 의존

- 없음 (선행 이슈)
- 후행: 01·02·04·06이 이 이슈의 토큰을 전제로 UI 작업
