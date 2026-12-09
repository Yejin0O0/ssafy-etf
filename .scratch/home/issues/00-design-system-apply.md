---
요구사항 ID: "—"
대분류: "공통"
중분류: "디자인 시스템"
소분류: "토큰 반영"
기능: "디자인 토큰을 레포에 반영"
기능 설명: "`.scratch/design-system/`의 A안 토큰은 이미 `frontend/src/shared/styles/theme.css`(원본)와 `docs/design/design-system.md`에 반영돼 있다. 남은 정리(ADR 0025 상태, scratch 사본 삭제)를 끝내고, 홈·헤더·캐러셀 UI 이슈(01·02·04·06)가 기존 토큰을 쓰도록 기준을 확정한다."
제한사항: "토큰 원본은 `frontend/src/shared/styles/theme.css` 하나다. 새 원본 파일을 만들지 않는다. scratch 사본(`.scratch/design-system/theme.css`)에는 `risk-*` 토큰이 없으므로 scratch 사본을 원본이나 문서에 덮어쓰지 않는다. 토큰을 바꿔야 하면 원본을 고치고 문서의 토큰 파일 블록을 같은 내용으로 맞춘다(`theme.spec.ts`가 둘의 동일성을 검사한다). 컴포넌트 구현은 이 이슈 범위 아님(01·02·04가 담당)."
접근권한: "비회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 디자인 토큰을 레포에 반영

> 전제: `.scratch/design-system/`의 A안(잉크 네이비 `#0e1638`, 블루 `#2433d6`, 흰 바탕 `#f5f8ff`, 둥근 모서리) 그대로 사용. ADR 0025(Tailwind v4)·0026(Storybook) 참고.
>
> 현재 상태: `frontend/src/assets/main.css`가 `frontend/src/shared/styles/theme.css`를 불러오고, 기본 팔레트·글자 크기·모서리·화면 구간을 `initial`로 지웠다. 글꼴(Pretendard Variable·JetBrains Mono)도 `main.css`에서 불러온다. `docs/design/design-system.md`에 토큰 표와 토큰 파일 블록이 있고 `theme.spec.ts`가 원본과 블록을 비교한다. scratch 사본과 원본의 차이는 원본에만 있는 `risk-*` 토큰뿐이다.

## 무엇을 만드는가

### FE

- 기존 원본 `frontend/src/shared/styles/theme.css`를 기준으로 쓴다. 새 원본 파일(`frontend/src/assets/theme.css` 등)을 만들지 않는다
- scratch 사본과 원본을 다시 비교해 원본에 빠진 토큰이 있으면 원본에 추가한다. 원본에만 있는 토큰(`risk-*` 등)은 지우지 않는다
- 원본을 고쳤으면 `docs/design/design-system.md`의 토큰 파일 블록을 같은 내용으로 맞춘다

### 문서

- 변경 근거: ADR 0025(Tailwind v4) 상태 확인 — 아직 `Proposed`면 `Accepted`로 승격 + `docs/adr/README.md` 반영. 이미 `Accepted`면 참조만

### 정리

- `.scratch/design-system/` 아래 참고 파일(design.md, plan.md, theme.css) 삭제 (토큰이 정식 반영됐으므로 CLAUDE.md "`.scratch` 초안을 지운다" 관례)

## 수용 기준

- [ ] 토큰 원본은 `frontend/src/shared/styles/theme.css` 하나뿐이고, 다른 원본 파일이 생기지 않는다
- [ ] 원본의 `risk-*` 토큰이 그대로 남아 있다
- [ ] `docs/design/design-system.md`의 토큰 파일 블록과 원본이 같아 `npm run test:unit`(`theme.spec.ts`)이 통과한다
- [ ] Tailwind 기본 팔레트가 비활성화되어 `text-gray-500` 등을 쓰면 색이 안 적용
- [ ] 홈·헤더 등 다른 이슈의 UI 코드에서 토큰 기반 유틸리티(`bg-brand`, `text-ink-body` 등)로 색·글꼴을 참조할 수 있음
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
