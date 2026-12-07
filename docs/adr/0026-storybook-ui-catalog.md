# 0026. FE UI 확인 : Storybook으로 토큰과 공통 컴포넌트를 보여준다

- 상태: Proposed
- 날짜: 2026-12-06
- 영역: FE
- 담당: 윤예진
- 관련: ADR 0025
- 참고: <https://storybook.js.org/docs/get-started/frameworks/vue3-vite>

## 맥락

- [디자인 시스템](../design/design-system.md) 문서는 규칙을 글로 적는다. 색·크기·버튼 모양은 글보다 화면으로 볼 때 빨리 맞춰진다.
- 디자인 시스템 아티팩트는 작성자 계정에만 있어 팀원이 같이 볼 수 없다.
- 공통 컴포넌트(`Base*`)를 화면에 붙이기 전에 상태별(비활성, 오류 등) 모습을 따로 확인할 곳이 필요하다.
- 팀원 모두 Claude Code로 구현한다. 공통 컴포넌트 목록과 사용 예가 코드 옆에 있으면 AI가 같은 컴포넌트를 다시 만들지 않는다.

## 결정

`frontend/`에 Storybook(`@storybook/vue3-vite`)을 두고 디자인 토큰과 `shared/components`의 공통 컴포넌트를 보여준다.

- 토큰은 `src/shared/styles/` 옆 MDX 문서 한 장(색·글자·모양)으로 보여준다.
- `shared/components`의 `Base*` 컴포넌트는 story 파일을 같은 폴더에 `BaseXxx.stories.ts`로 둔다. 공통 컴포넌트를 추가하는 PR에 story를 함께 넣는다.
- 도메인(`features/*`) 컴포넌트의 story는 선택이다.
- 버전은 10.x를 쓴다. 11은 2026-12-01에 나와 아직 이르다.

## 검토한 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| **Storybook 10 (채택)** | Vue 3 + Vite 공식 지원. 사용자가 많아 자료가 많다. 정적 빌드를 배포하면 링크 하나로 팀이 같이 본다 | 의존성과 설정 파일이 늘고, 설치 크기가 크다 |
| Histoire | Vue 전용이라 가볍다 | 자료와 애드온이 적어 막히면 풀기 어렵다 |
| 디자인 시스템 아티팩트만 | 설치할 것이 없다 | 팀원이 볼 수 없고, 실제 Vue 컴포넌트가 아니다 |
| 문서만 | 가장 단순하다 | 컴포넌트 상태를 눈으로 확인할 곳이 없다 |

## 결과

- `frontend/`에 `.storybook/`, `npm run storybook`, `npm run build-storybook`이 생긴다.
- 공통 컴포넌트를 추가·변경하면 story도 함께 고친다. 리뷰어는 Storybook 화면으로 확인할 수 있다.
- 정적 빌드 배포(GitHub Pages 등)는 이 결정에 넣지 않는다. 필요해지면 따로 정한다.

## 다시 검토할 조건

- story를 함께 고치지 않는 PR이 반복되면 CI에서 `build-storybook`을 검사하는 것을 검토한다.
- Storybook 11이 안정되면 업그레이드를 검토한다.

## 변경 이력

- 2026-12-06: 작성
