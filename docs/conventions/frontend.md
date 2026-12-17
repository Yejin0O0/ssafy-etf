# FE 컨벤션

> 원본: 노션 「FE」 (2026-12-03 내보내기에서 이전)

> 핵심 규칙 요약은 `frontend/CLAUDE.md`에 둔다. 이 문서를 복사하지 않고 20~30줄 요약과 이 문서 링크만 담는다: 실행·테스트·검사 명령, 도메인 폴더 규칙(3번), 꼭 지킬 것(토큰을 localStorage·sessionStorage에 두지 않기, `package.json`에 없는 패키지 import 금지, 도메인 안쪽 파일 직접 import 금지, 스타일은 디자인 토큰 클래스만 쓰기). 파일은 FE 프로젝트를 만들 때 함께 만든다.

>
> **팀과 함께 정할 항목**
>
> - 도메인 목록 → 확정 ([BE](backend.md) 3번 표)
> - API 호출 방식 → 확정 (6번)
> - 공통 오류 응답 형식과 오류 코드 체계 → 확정 (공통 API 규약 6·7번)
> - ETF 데이터 기준 → 확정 (공통 API 규약 4번)
> - 용어집의 코드 표기 확정 → 4번

## 1. 스택·명령어

- 언어 : TypeScript
- 프레임워크 : Vue 3 + Vite
- 라우팅 : Vue Router
- 상태 관리 : 서버 상태는 TanStack Query(`@tanstack/vue-query`), 화면 상태는 Pinia
- HTTP 클라이언트 : axios (`shared/api/client.ts`의 `http` 인스턴스)
- 테스트 : Vitest
- 스타일 : Tailwind CSS v4 + 디자인 토큰 (11번)
- UI 확인 : Storybook 10 (11번)
- 패키지 매니저 : npm
- Node 버전 : 26 (Active LTS). `frontend/.nvmrc`에 `26`을 적고, `package.json`의 `engines`도 같은 버전으로 맞춘다.
- 각 패키지의 버전은 `package.json`에 적힌 버전을 따른다.

### 실행 명령

`frontend/`에서 실행한다.

| 작업 | 명령 |
| --- | --- |
| 의존성 설치 | `npm ci` |
| 개발 서버 | `npm run dev` |
| 빌드 | `npm run build` |
| 빌드 결과 미리보기 | `npm run preview` |
| 단위 테스트 | `npm run test:unit` |
| 타입 검사 | `npm run type-check` |
| 린트 (자동 수정) | `npm run lint` |
| 린트·포맷 검사만 (CI와 같다) | `npm run check:lint` |
| 포맷 | `npm run format` |
| Storybook | `npm run storybook` |
| Storybook 정적 빌드 | `npm run build-storybook` |

- 위 명령은 create-vue 기본 구성 기준이다. 프로젝트 생성 후 `package.json`의 scripts와 대조해 확정한다.
- 패키지는 `npm install`로만 추가하고 `package-lock.json`을 함께 커밋한다.
- `package.json`에 선언하지 않은 패키지를 import하면 `npm run lint`가 오류를 낸다.
- 다른 패키지 매니저의 lock 파일(`pnpm-lock.yaml`, `yarn.lock`)을 만들지 않는다.
- 패키지 매니저 선택 근거 : [FE 패키지 매니저 : npm](../adr/0014-npm-package-manager.md)

## 2. 코드 스타일

- 포매터 : Prettier — 설정 파일 `frontend/.prettierrc.json`
- 린터 : ESLint flat config — 설정 파일 `frontend/eslint.config.ts`
- `.eslintrc*` 형식의 설정 파일은 쓰지 않는다.
- create-vue 기본 구성에 oxlint가 들어 있어 `npm run lint`는 oxlint → ESLint 순서로 실행한다. 설정 파일은 `frontend/.oxlintrc.json`이다.

| 패키지 | 역할 |
| --- | --- |
| `eslint` | 린터 본체 |
| `eslint-plugin-vue` | `.vue` 파일 규칙 |
| `@vue/eslint-config-typescript` | TypeScript 규칙을 `.vue`에도 적용하고 파서를 설정 |
| `eslint-config-prettier` | Prettier와 겹치는 규칙을 끔 |
| `eslint-plugin-import-x` | `import-x/no-extraneous-dependencies`로 `package.json`에 없는 패키지 import를 금지. recommended에 포함되지 않아 직접 켠다 |
| `eslint-import-resolver-typescript` | `@/` 같은 경로 별칭을 해석해 외부 패키지로 잘못 판단하지 않게 함 |

- `@vue/eslint-config-typescript`는 버전에 따라 설정 헬퍼 이름이 다르다(`defineConfigWithVueTs`, `withVueTs`). 설정을 고칠 때는 설치된 버전의 README를 기준으로 한다. `eslint-plugin-import-x`도 같다.

### 자동 검사

| 시점 | 실행 내용 | 도구 |
| --- | --- | --- |
| 커밋 전 | 변경된 파일만 Prettier 포맷 + ESLint 자동 수정 | `husky`, `lint-staged` |
| PR | `check:lint`(oxlint·ESLint·Prettier를 고치지 않고 검사만), `type-check`, `test:unit`, `build` | GitHub Actions. 실패하면 병합하지 않는다 |

- 커밋 훅은 `--no-verify`로 건너뛸 수 있다. 최종 기준은 PR의 CI 결과다.
- CI 워크플로는 `.github/workflows/frontend-ci.yml`에 두고, `frontend/**`가 바뀐 PR에서만 실행한다. 디자인 토큰 블록을 검사하는 테스트가 있어 `docs/design/design-system.md`가 바뀐 PR에서도 실행한다.
- `.git`은 저장소 루트에, `package.json`은 `frontend/`에 있다. 그래서 `prepare` 스크립트가 `cd .. && husky frontend/.husky`로 훅을 건다. `npm ci`(또는 `npm install`)를 한 번 하면 커밋 훅이 켜진다. 훅 내용은 `frontend/.husky/pre-commit`, 검사 대상은 `package.json`의 `lint-staged`에 있다.
- 커밋 없이 작업을 끝낼 때(AI 작업 포함)는 마치기 전에 `npm run lint`와 `npm run type-check`를 실행한다.
- 린트 규칙을 끄는 주석(`eslint-disable`)은 이유를 함께 적을 때만 쓴다.

### FE 추가 규칙

- Prettier는 create-vue 기본 설정을 그대로 쓴다. 세부 값은 `.prettierrc.json`을 따른다.
- ESLint는 기본 설정에 아래 규칙을 추가한다.

| 규칙 | 설정 | 이유 |
| --- | --- | --- |
| `no-console` | error (`console.error`는 허용) | 디버깅용 로그가 커밋되지 않게 한다 |
| `@typescript-eslint/no-explicit-any` | error | `any`로 타입 검사를 피해 가지 않게 한다 |
| `no-restricted-imports` | error | 다른 도메인의 내부 파일을 직접 import하지 못하게 한다 (3. 디렉토리 구조). `shared/api` 밖에서 `axios`를 import하지 못하게 한다 (6. API 호출) |

## 3. 디렉토리 구조

- 코드는 서비스의 도메인을 기준으로 `features/` 아래에 나눈다. 도메인 이름은 BE 패키지 이름과 맞춘다.
- 한 도메인의 컴포넌트, 컴포저블, API 호출, 스토어는 해당 도메인 폴더에 둔다.
- 두 개 이상의 도메인에서 쓰는 코드는 `shared/`에 둔다. (BE의 `global`에 대응)
- `pages/`에는 라우트와 1:1로 연결되는 페이지 컴포넌트만 둔다. 라우트 주소·화면 권한·로그인 뒤 돌아올 곳은 [화면·라우트 대응표](../design/routes.md)를 따른다.
- 도메인마다 `index.ts`를 두고, 다른 도메인에서 써도 되는 것만 여기서 export한다.
- 다른 도메인과 `pages/`에서는 `@/features/etf`처럼 도메인 폴더로만 import한다. `@/features/etf/components/...`처럼 안쪽 파일을 직접 import하지 않는다. (`no-restricted-imports`가 막는다)
- 같은 도메인 안에서는 상대 경로(`./`, `../`)로 import한다.
- 도메인끼리 서로를 import하는 순환을 만들지 않는다. 양쪽에서 필요한 코드는 `shared/`로 옮긴다.

```tsx
// features/etf/index.ts — 다른 도메인에 공개할 것만 export
export { default as EtfSummaryCard } from './components/EtfSummaryCard.vue'
export { useEtfDetail } from './api/useEtfDetail'
export type { EtfSummary } from './types'

// features/interest-etf/components/InterestEtfList.vue
import { EtfSummaryCard, useEtfDetail } from '@/features/etf'                // O
import EtfSummaryCard from '@/features/etf/components/EtfSummaryCard.vue'   // X
```

- 도메인 안의 하위 폴더(`api/`, `components/`, `composables/`, `stores/`)는 필요할 때 만든다. 빈 폴더를 미리 만들지 않는다.

```text
frontend/src/
├── main.ts
├── App.vue
├── router/
│   └── index.ts
├── pages/                      # 라우트 진입점, 조립만 한다
│   ├── EtfListPage.vue
│   ├── EtfDetailPage.vue
│   └── InterestEtfPage.vue
├── features/
│   ├── etf/
│   │   ├── api/                # etfKeys.ts, useEtfList.ts, useEtfDetail.ts
│   │   ├── components/         # EtfSummaryCard.vue
│   │   ├── composables/
│   │   └── index.ts            # 다른 도메인에 공개할 것만 export
│   ├── interest-etf/
│   │   ├── components/
│   │   └── stores/             # useInterestEtfStore.ts
│   └── risk-profile/           # 투자성향 (용어집 riskProfile). 회원 프로필은 member 도메인
├── shared/
│   ├── api/                    # API 클라이언트, 명세에서 생성한 타입 (6. API 호출)
│   ├── config/                 # 환경변수 읽기 (10. 환경변수)
│   ├── components/             # BaseButton.vue, BaseErrorState.vue, BaseEmptyState.vue
│   ├── composables/            # useToast.ts
│   └── format/                 # 숫자·통화·날짜 표시 함수
└── assets/
```

- 위 트리의 도메인 이름(`etf`, `interest-etf`, `risk-profile`)은 예시다. 투자성향은 회원 프로필과 구분하기 위해 `risk-profile`(코드 표기 `riskProfile`)을 쓴다. 도메인 목록은 [BE 컨벤션](backend.md) 3절의 표를 따른다(`auth`, `member`, `etf`, `recommendation`, `interest-etf`, `risk-profile`, `evaluation`).

## 4. 네이밍

- Vue 코드는 [Vue 공식 스타일 가이드](https://vuejs.org/style-guide/)를 따르고, 팀 규칙은 아래에 적는다.

| 대상 | 규칙 | 예시 |
| --- | --- | --- |
| 컴포넌트 파일 | PascalCase, 두 단어 이상 | `EtfSummaryCard.vue` |
| 페이지 컴포넌트 | PascalCase + `Page` | `EtfDetailPage.vue` |
| 공통 기본 컴포넌트 | `Base` 접두사 | `BaseButton.vue` |
| 컴포저블 | `use` 접두사 + camelCase | `useEtfDetail.ts` |
| Pinia 스토어 | `use`로 시작하고 `Store`로 끝낸다. 스토어 id는 도메인 이름 | `useInterestEtfStore`, `'interest-etf'` |
| query key 객체 | 도메인 이름 + `Keys` | `etfKeys` |
| 그 외 TS 파일 | camelCase, 대표 함수 이름과 같게 | `formatPercent.ts` |
| 타입·인터페이스 | PascalCase, `I` 접두사를 붙이지 않는다 | `EtfSummary` |
| 폴더 | 소문자, 여러 단어면 kebab-case | `features/etf`, `shared/format` |
| 상수 | UPPER_SNAKE_CASE | `MAX_INTEREST_ETF_COUNT` |
| boolean 변수 | `is` / `has` / `can` 접두사 | `isSelected` |

- 템플릿에서 컴포넌트는 PascalCase 태그로 쓴다. (`<EtfSummaryCard />`)
- 약어는 한 단어처럼 쓴다. `ETFDetail`이 아니라 `EtfDetail`, `APIClient`가 아니라 `ApiClient`로 쓴다.
- 도메인 용어의 영문 표기는 용어집을 따른다. (예: 총보수, 추적오차, 기준일) : [GLOSSARY.md](../../GLOSSARY.md)

## 5. 컴포넌트 작성

### 기본 형식

- `<script setup lang="ts">`와 Composition API로 작성한다. Options API는 쓰지 않는다.
- props는 `defineProps<{ ... }>()`로 타입을 선언하고, 이벤트는 `defineEmits`로 선언한다.
- 자식 컴포넌트는 props를 직접 수정하지 않는다. 값을 바꿔야 하면 emit으로 부모에 알리고, 양방향 바인딩이 필요하면 `defineModel`을 쓴다.

### 컴포넌트를 나누는 기준

- `pages/`의 컴포넌트는 라우트 진입점이다. 데이터 조회 컴포저블을 호출하고 하위 컴포넌트를 조립하는 일만 한다.
- 화면 안에서 따로 이름 붙일 수 있는 영역(예: ETF 요약 카드, 보수 비교 표)은 별도 컴포넌트로 나눈다.
- 계산·가공 로직은 컴포저블(`useXxx`)이나 순수 함수로 빼고, 컴포넌트에는 화면 표시와 이벤트 연결만 남긴다.
- 한 도메인에서만 쓰는 컴포넌트는 해당 `features/<도메인>/components/`에 두고, 두 개 이상의 도메인에서 쓰면 `shared/components/`로 옮긴다.

### 상태 관리

| 상태 종류 | 예시 | 관리 위치 |
| --- | --- | --- |
| 서버 상태 | ETF 목록, ETF 상세, 비교 데이터 | TanStack Query — `features/*/api/`의 컴포저블 |
| 여러 화면이 공유하는 화면 상태 | 투자성향 검사 결과 | Pinia — `features/*/stores/` |
| 주소로 공유·복원하는 화면 상태 | 비교 화면에 담은 ETF(`/compare?codes=`), 목록 검색어·정렬 | 라우트 쿼리 — Pinia에 복사하지 않는다 |
| 한 컴포넌트 안의 상태 | 모달 열림 여부, 입력 중인 값 | `ref` / `reactive` |

- 서버에서 받은 데이터를 Pinia에 복사해 저장하지 않는다.
- `useQuery`, `useMutation`은 `features/*/api/`의 컴포저블 안에서만 호출한다. 컴포넌트에서 직접 호출하지 않는다.
- query key는 도메인마다 key 객체를 하나 두고 거기서만 만든다. 컴포넌트나 컴포저블에서 key 배열을 직접 적지 않는다.
- key는 큰 범위에서 작은 범위 순서로 만든다. (`['etf']` → `['etf', 'list']` → `['etf', 'list', 조건]`) 이렇게 해두면 `['etf', 'list']` 하나로 목록 조회를 한 번에 갱신할 수 있다.
- 조회 결과를 바꾸는 값(id, 필터, 정렬, 페이지)은 빠짐없이 key에 넣는다. 하나라도 빠지면 조건을 바꿔도 이전 결과가 그대로 보인다.
- 다른 도메인의 데이터를 조회할 때는 key를 새로 만들지 않고 그 도메인의 key 객체를 가져다 쓴다. 예를 들어 비교 화면에서 ETF 상세를 조회할 때는 `etfKeys.detail`을 쓴다.
- 데이터를 변경한 뒤 관련 query를 갱신한다. 단, ETF 일반 목록의 뒤로가기 스냅샷과 보이는 추천 카드는 [MVP 목록 유지 규칙](../requirements/etf-list.md)에 따라 유지한다. 관심 목록·상세의 회원 상태는 필요한 시점에 다시 조회한다. 목록 정렬 변경은 추천 query를 무효화하지 않는다.
- ETF 검색 드롭다운은 입력별 요청을 구분하고 이전 응답이 현재 입력을 덮지 않게 한다. 일반 목록·추천의 탭 포커스 자동 재조회는 화면 유지 규칙을 지키도록 설정한다. 인증 계정이 바뀌면 이전 계정의 개인화 캐시·스냅샷을 분리하고 재사용하지 않는다.
- 서버 상태 도구 선택 근거 : [0015 FE 서버 상태 관리](../adr/0015-tanstack-query-server-state.md)

```tsx
// features/etf/api/etfKeys.ts
export const etfKeys = {
  all: ['etf'] as const,
  lists: () => [...etfKeys.all, 'list'] as const,
  list: (params: MaybeRef<EtfListParams>) => [...etfKeys.lists(), params] as const,
  details: () => [...etfKeys.all, 'detail'] as const,
  detail: (id: MaybeRef<string>) => [...etfKeys.details(), id] as const,
}
// queryClient.invalidateQueries({ queryKey: etfKeys.lists() }) → 조건과 상관없이 모든 목록 조회를 갱신
```

## 6. API 호출

- 타입은 openapi-typescript로 API 명세에서 생성하고, 호출은 `shared/api/client.ts`의 axios 인스턴스(`http`)로만 한다.
- 선택 근거 : [FE API 호출 : openapi-typescript + axios](../adr/0016-openapi-typescript-axios.md)
- 명세를 만드는 방식은 공통 API 규약 8번을 따른다.

### 타입 생성

| 작업 | 명령 |
| --- | --- |
| 타입 생성 | `npm run gen:api` |

```json
// package.json
"gen:api": "openapi-typescript http://localhost:8080/v3/api-docs -o src/shared/api/schema.d.ts"
```

- 로컬 BE 서버를 실행한 뒤 생성한다.
- openapi-typescript 7.x는 peer dependency로 TypeScript 5만 선언하지만 TypeScript 6에서도 생성이 된다(2026-12-07 확인). 그래서 `package.json`의 `overrides`로 프로젝트의 TypeScript를 쓰게 했다. TypeScript 6을 지원하는 버전이 나오면 `overrides`를 지운다.
- 생성한 `shared/api/schema.d.ts`는 커밋하고, 손으로 고치지 않는다. ESLint·Prettier 검사 대상에서 제외한다.
- API를 추가하거나 바꾼 PR에서는 `schema.d.ts`를 다시 생성해 함께 올린다. API 변경이 diff에 보이고, 깨진 FE 코드는 `type-check`에서 걸린다.

### 타입 사용

- 요청·응답 타입을 직접 정의하지 않는다. 도메인의 `types.ts`에서 생성된 타입에 별칭만 붙인다.
- 화면에서만 쓰는 가공 타입은 생성된 타입을 기반으로 만든다. (`Pick`, `Omit` 등)
- 예외는 오류 응답 타입만이다. API 규약 6번 기준으로 `shared/api/errors.ts`에 한 번만 정의한다.

```tsx
// features/etf/types.ts
import type { components } from '@/shared/api/schema'

export type EtfDetail = components['schemas']['EtfDetailResponse']
```

### 호출

- `axios`는 `shared/api/client.ts`에서만 import한다. 다른 파일은 여기서 만든 `http` 인스턴스를 쓰고, `fetch`나 다른 HTTP 라이브러리를 쓰지 않는다. (`no-restricted-imports`로 막는다)
- 도메인 API 함수는 axios 응답 객체가 아니라 `data`만 반환한다.
- 도메인의 API 함수는 `features/*/api/`에 두고, 응답 타입을 생성된 타입으로 지정한다.
- TanStack Query가 넘겨주는 `signal`을 전달해서, 화면을 떠나면 요청이 취소되게 한다.
- 시간 초과는 10초다. (`http` 인스턴스의 `timeout`)
- API는 `/api`로 시작하는 상대 경로로 호출한다. 로컬은 Vite 프록시, 배포는 Nginx가 BE로 넘긴다. `localhost:8080`을 직접 호출하면 Refresh 쿠키가 붙지 않는다.
- 호출 주소는 `shared/api/paths.ts`의 `apiPath(메서드, 경로, 값)`로 만들고, 문자열로 직접 쓰지 않는다. 경로는 생성된 `schema.d.ts`의 `paths`에 그 메서드로 있는 것만 받으므로, BE가 경로·메서드를 바꾸거나 지우면 예전 주소를 쓰는 곳이 `type-check`에서 걸린다. 응답 형태가 그대로인 경로 변경도 이렇게 찾는다. 인터셉터가 경로 접두어를 비교하는 상수(`AUTH_PATH`)는 호출 주소가 아니므로 예외다.

```tsx
// shared/api/paths.ts
import type { paths } from './schema'

type Method = 'get' | 'post' | 'put' | 'patch' | 'delete'

// 명세에 그 메서드가 있는 경로만 고른다
export type ApiPath<M extends Method> = {
  [P in keyof paths]: paths[P][M] extends undefined ? never : P
}[keyof paths]

// {ticker} 같은 자리를 값으로 채워 실제 주소를 만든다
export function apiPath<M extends Method>(
  _method: M,
  path: ApiPath<M>,
  params: Record<string, string | number> = {},
) {
  return path.replace(/\{(\w+)\}/g, (_, key: string) => encodeURIComponent(String(params[key])))
}
```

```tsx
// shared/api/errors.ts
export type FieldError = { field: string; code: string; reason: string }
export type ProblemDetail = { status: number; code: string; detail?: string; errors: FieldError[] }

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly errors: FieldError[]

  constructor(status: number, code: string, errors: FieldError[]) {
    super(code)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.errors = errors
  }
}

export class NetworkError extends Error {
  readonly kind: 'offline' | 'timeout'

  constructor(kind: 'offline' | 'timeout') {
    super(kind)
    this.name = 'NetworkError'
    this.kind = kind
  }
}
```

```tsx
// shared/api/client.ts
import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { ApiError, NetworkError, type ProblemDetail } from './errors'

// baseURL 없이 /api 상대 경로로 호출한다
export const http = axios.create({ timeout: 10_000 })

// 인증 API 경로 (API 규약 9번)
const AUTH_PATH = '/api/v1/auth/'

// 아래 코드는 오류 처리 흐름의 축약 예시다. 실제 구현에는 인증 세대 확인과
// 인증 전환·재발급 직렬화가 필요하다(아래 인증 상태 변경 중 요청 참고).
type AuthHandlers = {
  getAccessToken: () => string | null
  refresh: () => Promise<string> // 새 Access 토큰을 반환
  onAuthFailure: () => void
}

let auth: AuthHandlers | null = null
let refreshing: Promise<string> | null = null

export function configureAuth(handlers: AuthHandlers) {
  auth = handlers
}

http.interceptors.request.use((config) => {
  const token = auth?.getAccessToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ProblemDetail>) => {
    const handlers = auth
    const config = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined

    const code = error.response?.status === 401 ? error.response.data?.code : undefined
    const isAuthApi = config?.url?.startsWith(AUTH_PATH) ?? false // 인증 API 응답은 재발급하지 않는다

    // Access 만료만 재발급 후 원래 요청을 1회 다시 보낸다
    if (code === 'AUTH_TOKEN_EXPIRED' && handlers && config && !config._retried && !isAuthApi) {
      config._retried = true
      try {
        // 동시에 만료된 요청들이 재발급 하나를 함께 기다린다. 실패하면 로그아웃은 한 번만 한다
        refreshing ??= handlers
          .refresh()
          .catch((e) => {
            handlers.onAuthFailure()
            throw e
          })
          .finally(() => {
            refreshing = null
          })
        const token = await refreshing
        config.headers.Authorization = `Bearer ${token}`
        return http(config)
      } catch {
        // 로그아웃은 위에서 처리했다. 원래 오류를 넘긴다
      }
    }

    // 서명·형식 오류는 바로 로그아웃한다. UNAUTHORIZED(비회원)는 화면에서 로그인을 안내한다
    if (code === 'AUTH_TOKEN_INVALID' && !isAuthApi) handlers?.onAuthFailure()

    throw toAppError(error)
  },
)

function toAppError(error: AxiosError<ProblemDetail>): Error {
  if (axios.isCancel(error)) return error // 화면 이동 등으로 취소됨
  if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') return new NetworkError('timeout')
  if (!error.response) return new NetworkError('offline')
  const problem = error.response.data
  return new ApiError(error.response.status, problem?.code ?? 'UNKNOWN', problem?.errors ?? [])
}
```

```tsx
// features/etf/api/etfApi.ts
import { apiPath, http } from '@/shared/api'
import type { EtfDetail } from '../types'

export async function fetchEtfDetail(ticker: string, signal?: AbortSignal) {
  const { data } = await http.get<EtfDetail>(apiPath('get', '/api/v1/etfs/{ticker}', { ticker }), { signal })
  return data
}

// features/etf/api/useEtfDetail.ts
export function useEtfDetail(ticker: MaybeRef<string>) {
  return useQuery({
    queryKey: etfKeys.detail(ticker),
    queryFn: ({ signal }) => fetchEtfDetail(toValue(ticker), signal),
  })
}
```

### 인증 상태 변경 중 요청

- 요청 시작 시 인증 세대(로그인 상태를 식별하는 값)를 기록한다. 로그인·로그아웃·계정 전환 시 세대를 변경하고 이전 개인화 캐시를 정리한다. 응답·오류·재발급 결과를 처리하거나 원 요청을 재전송하기 전 세대를 다시 확인해 달라졌으면 화면·캐시·Access 토큰에 반영하지 않고 재전송이나 새 계정의 로그아웃을 실행하지 않는다. 취소 요청만으로 서버 처리가 취소됐다고 가정하지 않는다.
- 재발급을 기다리는 요청은 같은 인증 세대끼리만 공유한다. 계정 전환 과정은 진행 중인 재발급 응답의 `Set-Cookie`가 새 로그인 쿠키를 덮어쓰지 않도록 재발급 완료와 인증 전환을 직렬화한다. 동일 브라우저의 여러 탭도 쿠키를 공유하므로 탭 간 조정을 포함해 구현·검증한다. 전환 후에는 새 인증 상태로 필요한 데이터를 다시 조회한다.
- 확인 사례: A 계정의 관심 ETF 조회·변경·재발급이 진행 중일 때 B로 전환해도 늦은 A 응답이 B 화면·캐시·인증을 바꾸거나 B 인증으로 재전송되지 않는다. 서버에서 이미 처리된 A의 변경은 A에 남을 수 있다.

### 인증 토큰과 재발급

- Access 토큰은 요청 인터셉터가 `Authorization: Bearer` 헤더로 붙인다. 컴포넌트나 도메인 API 함수에서 헤더를 직접 넣지 않는다.
- 401은 응답의 `code`로 나눠 처리한다. (API 규약 7·9번)
  - `AUTH_TOKEN_EXPIRED` : `/api/v1/auth/refresh`로 재발급한 뒤 원래 요청을 1회 다시 보낸다. 재발급도 실패하면 로그아웃 처리한다.
  - `AUTH_TOKEN_INVALID` : 재발급하지 않고 바로 로그아웃 처리한다.
  - `UNAUTHORIZED` : 재발급하지 않고 화면에서 로그인을 안내한다.
  - `AUTH_LOGIN_FAILED` : 재발급하지 않고 로그인 입력 화면에 오류를 안내한다.
  - `AUTH_REFRESH_INVALID`·`AUTH_REFRESH_REUSED` : 인증 상태를 정리하고 API 오류 코드표에 따라 안내한다.
  - 그 밖의 코드는 API 규약의 인증 오류 코드표에 따른다.
- `AUTH_REFRESH_RETRY`를 받으면 `authStore.refresh()`에서 재발급을 최대 1회 더 시도한다. 새 쿠키가 전달되지 않아 재시도도 실패한 경우 추가 반복 없이 재로그인을 안내한다. 동시 요청·여러 탭·응답 유실에 대해 이 동작을 검증한다.
- 여러 요청이 동시에 401을 받아도 재발급 요청은 하나만 보내고, 나머지는 그 결과를 기다렸다가 다시 보낸다. Refresh Rotation에서는 사용한 토큰의 재사용이 감지되면 해당 로그인 family가 폐기될 수 있기 때문이다.
- `/api/v1/auth/`로 시작하는 요청은 재발급 대상에서 뺀다. 재발급 요청 자체가 401을 받을 때 무한 반복되지 않게 하고, 로그인 실패(`AUTH_LOGIN_FAILED`)가 재발급으로 이어지지 않게 하기 위해서다.
- `shared/`는 `features/`를 import하지 않는다. 토큰 읽기·재발급·로그아웃 처리는 `main.ts`에서 `configureAuth`로 넘긴다.

```tsx
// main.ts
const authStore = useAuthStore(pinia)

configureAuth({
  getAccessToken: () => authStore.accessToken,
  refresh: () => authStore.refresh(), // 새 Access 토큰을 반환. AUTH_REFRESH_RETRY면 1회 더 시도
  onAuthFailure: () => authStore.logout(),
})
```

### 재시도

- 7번의 재시도 규칙(4xx는 다시 요청하지 않고, 5xx와 네트워크 오류만 1회)은 `QueryClient` 기본값에서 아래처럼 구현한다.

```tsx
const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status < 500) return false
        return failureCount < 1
      },
    },
  },
})
```

## 7. 오류 처리

### 오류 메시지

- 서버 오류 응답은 API 규약을 따른다 : [API 규약](api.md)  → API 규약 6·7번
- 오류 코드를 사용자 메시지로 바꾸는 표는 `shared/api/errorMessages.ts` 한 곳에서 관리한다.
- 서버가 보낸 메시지나 오류 코드를 화면에 그대로 띄우지 않는다. 표에 없는 코드는 기본 메시지를 보여준다.
- 네트워크 끊김과 시간 초과는 서버 오류와 구분해 안내한다.
- 입력값 검증 오류(400)는 해당 입력 필드 아래에 표시한다.
- 데이터 변경(`useMutation`)이 실패하면 알림으로 알리고, 사용자가 입력한 값은 지우지 않는다.

### 조회 화면의 네 가지 상태

| 상태 | 조건 | 화면 |
| --- | --- | --- |
| 로딩 | `isPending` | 스켈레톤 |
| 오류 | `isError` | `BaseErrorState`와 다시 시도 버튼(`refetch`) |
| 빈 상태 | 성공했지만 데이터가 없음 | `BaseEmptyState`와 다음 행동 안내(예: 필터 초기화) |
| 성공 | 데이터가 있음 | 정상 화면 |

- 조회 화면은 네 가지 상태를 모두 처리한다. 하나라도 빠지면 완료로 보지 않는다. 빈 상태의 다음 행동 안내는 기본 규칙이며, 관심 ETF 빈 목록처럼 기능 명세가 별도로 정한 화면은 해당 명세를 우선한다.
- 조회 요청(`queries`)은 4xx 오류를 다시 요청하지 않고, 5xx와 네트워크 오류만 1회 다시 요청한다. 이 설정은 `QueryClient` 기본값에서 한 번만 정하고 화면별로 바꾸지 않는다. 데이터 변경 요청은 일괄 자동 재시도를 적용하지 않고 각 기능의 중복 처리·실패·재시도 규칙을 따른다. 인증 재발급은 별도 인증 규칙을 따른다.

### 빈 값·누락값 표시

- 값이 없는 데이터(`null`)는 [결측 사유](../../GLOSSARY.md)에 따라 표시한다. 0으로 바꾸지 않는다. 0과 데이터 없음은 다른 뜻이다.

| 결측 사유 | 뜻 | 표시 |
|---|---|---|
| 미확인 (기본) | 출처가 값을 주지 않았거나 받지 못했다 | `-`와 툴팁 "데이터 미확인" |
| 미공개 | 출처가 공개하지 않는 값이다 (예: 구성 비중, MVP-D03) | '미공개' |
| 해당 없음 | 그 ETF에는 해당하지 않는 항목이다 (예: 주식이 아닌 ETF의 투자 지역, 상장 기간보다 긴 기간 수익률) | 항목을 숨기거나 `-`와 이유를 표시 (기능 명세를 따른다) |
| 확인 중 | 서비스가 값을 다시 확인·계산하는 중이다 (예: 위험 수준, MVP-D05) | '… 확인 중' 문구 |

- 결측 사유는 응답의 `missingReasons`에서 읽는다(공통 API 규약 4번). FE는 다른 필드를 조합해 사유를 추측하지 않는다. `null`인데 맵에 키가 없으면 '미확인'이다.
- 사유를 표시로 바꾸는 일은 `shared` 공통 함수 하나에서만 한다. '해당 없음'을 숨길지 `-`와 이유로 보일지 같은 화면별 표시는 기능 명세를 따른다.
- 빈 값 기호는 `-` 하나만 쓴다. `—` 같은 다른 기호를 쓰지 않는다.
- 수익률, 보수, 금액 같은 숫자는 `shared/format`의 함수로만 표시한다. 컴포넌트에서 `toFixed`, `toLocaleString`을 직접 쓰지 않는다.
- 수익률과 가격 옆에는 기준일을 함께 표시한다.
- 상승은 빨강, 하락은 파랑으로 표시한다. (국내 증시 관례)
- 서버가 누락값과 기준일을 내려주는 형식은 공통 API 규약 4번을 따른다.

## 8. 로깅

- MVP에서는 별도의 로그 수집 도구를 쓰지 않고 브라우저 콘솔에만 남긴다.
- 개발 중에 쓴 `console.log`는 커밋하지 않는다. (`no-console`이 막는다)
- 커밋하는 로그는 예상하지 못한 오류의 `console.error`뿐이다. 4xx나 빈 결과처럼 예상할 수 있는 실패는 기록하지 않는다.
- 오류는 아래 두 곳에서만 기록하고, 컴포넌트나 컴포저블에서 같은 오류를 다시 기록하지 않는다.
  - 서버 조회 오류 : `QueryCache`의 `onError`
  - 그 외 처리되지 않은 오류 : `app.config.errorHandler`
- **토큰, 투자성향 검사 답변 같은 사용자 입력, API 응답 전체를 로그로 출력하지 않는다.**

### 추후 확장 고려

아래는 필요할 때 검토할 항목이며, 현재 필수 적용 규칙은 아니다.

| 확장 항목 | 필요한 상황과 고려할 내용 |
| --- | --- |
| request ID 표시 | BE가 request ID를 도입하면 응답 헤더의 ID를 오류 로그와 오류 화면에 함께 표시해, 사용자 문의를 서버 로그와 연결한다. 헤더 이름은 `X-Request-Id`다([API 규약](api.md) 10절). |
| 오류 수집 도구 | 배포 후 사용자 환경에서 생긴 오류를 확인해야 하면 Sentry 같은 도구를 검토한다. 수집하는 정보에 민감정보가 없는지 함께 확인한다. |
| 사용자 행동 분석 | 어떤 화면에서 이탈하는지 등을 봐야 할 때 도입을 검토한다. 수집 항목과 동의 절차를 먼저 정한다. |

## 9. 테스트

- 도구 : Vitest, 컴포넌트 테스트가 필요하면 Vue Test Utils
- 실행 : `npm run test:unit` (파일을 고치면 다시 실행된다), 한 번만 실행할 때는 `npm run test:unit -- --run`

### 무엇을 테스트하는가

| 우선순위 | 대상 | 예시 |
| --- | --- | --- |
| 필수 | 표시·계산하는 순수 함수 | `shared/format`의 포맷 함수, 수익률·보수 비교 계산, 테스트 진행률 계산. 투자성향 채점과 추천 조건 산출은 BE 테스트 대상 |
| 필수 | 수정한 버그 | 버그를 재현하는 테스트를 먼저 추가하고 고친다 |
| 권장 | 규칙이 있는 스토어·컴포저블 | 비교 화면에 담을 수 있는 최대 개수, 중복 담기 방지, 주소 정리 |
| 선택 | 조건에 따라 화면이 달라지는 컴포넌트 | 조회 화면의 네 가지 상태 |

- API 호출 자체, TanStack Query 동작, 단순히 값을 보여주기만 하는 컴포넌트는 테스트하지 않는다.
- E2E 테스트는 MVP 범위에서 쓰지 않는다. 필요해지면 Playwright를 검토한다.

### 작성 규칙

- 테스트 파일은 대상 파일 옆에 `대상이름.spec.ts`로 둔다.
- 테스트 이름은 한국어로, 어떤 입력에서 어떻게 동작하는지 적는다.
- 실제 API나 외부 ETF 데이터를 호출하지 않는다. 고정된 예시 데이터를 쓰고, 예시 데이터는 실제 데이터처럼 보이지 않게 만든다. (예: 종목명 `테스트ETF`)
- 테스트는 실행 순서에 의존하지 않게 작성한다.
- 작업을 마치기 전에 관련 테스트를 실행한다.

```tsx
// shared/format/formatPercent.spec.ts
import { describe, expect, it } from 'vitest'
import { formatPercent } from './formatPercent'

// 입력은 소수 비율이다. 0.1234 = 12.34% (공통 API 규약 4번)
describe('formatPercent', () => {
  it('소수점 둘째 자리까지 %로 표시한다', () => {
    expect(formatPercent(0.1234)).toBe('12.34%')
  })

  it('값이 없으면 -로 표시한다', () => {
    expect(formatPercent(null)).toBe('-')
  })

  it('0은 -가 아니라 0.00%로 표시한다', () => {
    expect(formatPercent(0)).toBe('0.00%')
  })
})
```

## 10. 환경변수

- 환경변수 이름은 `VITE_` + UPPER_SNAKE_CASE로 쓴다. (예: `VITE_API_BASE_URL`)
- **Vite는 `VITE_`로 시작하는 값을 빌드 결과(JS 번들)에 그대로 넣는다. 누구나 브라우저에서 볼 수 있으므로 비밀정보를 넣지 않는다.**
- 외부 ETF 데이터 API 키, 토큰 같은 비밀정보는 FE에 두지 않는다. 외부 API는 BE를 거쳐 호출한다.
- 필요한 변수 목록은 실제 값 없이 `frontend/.env.example`에 적어 커밋한다.
- 각자 `frontend/.env.local`을 만들어 값을 넣는다. `.gitignore`에 `*.local`이 있는지 확인한다.
- 변수를 추가하면 `.env.example`과 `env.d.ts`의 `ImportMetaEnv` 타입을 함께 고친다.
- `import.meta.env`는 `shared/config/env.ts`에서만 읽는다. 다른 파일은 여기서 import한다.

## 11. 스타일

- 스타일은 Tailwind CSS v4로 작성한다. 선택 근거 : [FE 스타일링 : Tailwind CSS v4 + 디자인 토큰](../adr/0025-tailwind-css-v4.md)
- 색·글자 크기·모서리·그림자는 디자인 토큰 클래스만 쓴다. `bg-[#2433d6]`, `text-[13px]` 같은 임의 값은 쓰지 않는다.
- 상승·하락은 색만으로 알리지 않고 부호나 화살표를 함께 붙인다.
- 토큰 목록, 공통 UI 규칙, 캐릭터 사용 규칙은 [디자인 시스템](../design/design-system.md)을 따른다.
- `shared/components`의 공통 컴포넌트는 같은 폴더에 `BaseXxx.stories.ts`를 둔다. 선택 근거 : [FE UI 확인 : Storybook](../adr/0026-storybook-ui-catalog.md)
