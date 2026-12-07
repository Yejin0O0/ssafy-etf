# frontend

Vue 3 + Vite + TypeScript FE다. 규칙 원본은 [FE 컨벤션](../docs/conventions/frontend.md)이고, 이 파일은 요약이다.

## 명령 (`frontend/`에서)

| 작업 | 명령 |
| --- | --- |
| 설치 | `npm ci` |
| 개발 서버 | `npm run dev` |
| 단위 테스트 1회 | `npm run test:unit -- --run` |
| 타입 검사 · 린트 | `npm run type-check`, `npm run lint` (CI와 같은 검사: `npm run check:lint`) |
| Storybook | `npm run storybook` |
| API 타입 생성 | `npm run gen:api` (BE를 `localhost:8080`에 띄운 뒤. `src/shared/api/schema.d.ts`를 커밋한다) |

작업을 마치기 전에 `npm run lint`와 `npm run type-check`, 관련 테스트를 실행한다.

## 폴더 (컨벤션 3번)

- `pages/`는 라우트 진입점, `features/<도메인>/`에 도메인 코드, 두 도메인 이상이 쓰는 코드는 `shared/`.
- 다른 도메인은 `@/features/<도메인>`(그 도메인의 `index.ts`)으로만 import한다. 안쪽 파일을 직접 import하지 않는다.
- API는 `@/shared/api`의 `http`와 `apiPath`로만 호출한다. 요청·응답 타입은 `schema.d.ts`에서 가져오고 직접 정의하지 않는다. `useQuery`·`useMutation`은 `features/*/api/`의 컴포저블에서만 쓴다.
- 공통 컴포넌트는 `shared/components/BaseXxx.vue`, 같은 폴더에 `BaseXxx.spec.ts`와 `BaseXxx.stories.ts`. 화면을 짜기 전에 Storybook 「공통」과 `shared/format`에 있는 것부터 쓴다.

## 꼭 지킬 것

- 인증 토큰을 localStorage·sessionStorage에 두지 않는다.
- `package.json`에 없는 패키지를 import하지 않는다.
- 스타일은 디자인 토큰 클래스만 쓴다(`text-ink`, `text-15`, `rounded-2xl`). `bg-[#...]` 같은 임의 값과 Tailwind 기본 색(`text-gray-500`)은 쓰지 않는다. 기준: [디자인 시스템](../docs/design/design-system.md)
- 주 버튼은 `BaseButton`(잉크 바탕), 한 화면에 하나. 버튼 바탕에 `brand`를 쓰지 않는다.
- 토큰을 바꾸면 `src/shared/styles/theme.css`와 디자인 시스템 문서의 토큰 블록을 같이 고친다(`theme.spec.ts`가 검사).
