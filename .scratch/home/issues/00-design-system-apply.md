---
요구사항 ID: "—"
대분류: "공통"
중분류: "디자인 시스템"
소분류: "ADR 정리"
기능: "ADR 0025 상태 정리"
기능 설명: "디자인 토큰은 이미 `frontend/src/shared/styles/theme.css`(원본)와 `docs/design/design-system.md`에 반영돼 있다. 근거 ADR 0025(Tailwind v4 + 디자인 토큰)가 아직 `Proposed`이므로 상태를 정리한다."
제한사항: "토큰 값·원본 파일은 바꾸지 않는다. ADR 상태와 목록만 고친다."
접근권한: "비회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# ADR 0025 상태 정리

> 전제: 토큰 원본은 `frontend/src/shared/styles/theme.css`다. `frontend/src/assets/main.css`가 불러오고, `docs/design/design-system.md`의 토큰 파일 블록과 `theme.spec.ts`로 동일성을 검사한다.

## 무엇을 만드는가

- ADR 0025(Tailwind v4 + 디자인 토큰)가 `Proposed`면 팀 합의를 확인하고 `Accepted`로 올린다. 변경 이력에 날짜와 이유를 남긴다
- `docs/adr/README.md` 목록의 상태를 같이 고친다
- 이미 `Accepted`면 할 일 없음으로 닫는다

## 수용 기준

- [ ] `docs/adr/0025-tailwind-css-v4.md`의 상태가 `Accepted`다
- [ ] `docs/adr/README.md` 목록의 0025 상태가 ADR 본문과 같다
- [ ] 토큰 원본(`theme.css`)과 `design-system.md`는 바뀌지 않는다

## 범위 밖

- 토큰 값 변경, 컴포넌트 구현
- 임의 색 사용을 자동 차단하는 ESLint 규칙

## 의존

- 없음. 홈 UI 이슈(01·02·04·06)는 이미 있는 토큰을 쓰므로 이 이슈를 기다리지 않는다
