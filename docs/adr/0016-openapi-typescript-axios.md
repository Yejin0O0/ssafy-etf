# 0016. FE API 호출 : openapi-typescript + axios

- 상태: Accepted
- 날짜: 기록 없음 (노션 원본에 날짜 없음)
- 영역: FE
- 담당: 윤예진
- 관련: —
- 참고: <https://github.com/openapi-ts/openapi-typescript/discussions/2559>

> 원본: 노션 「FE API 호출 openapi-typescript + axios」 (2026-12-03 내보내기에서 이전)

## 맥락

- BE는 springdoc-openapi로 API 명세를 자동 생성한다. FE는 이 명세에서 타입을 생성해 타입을 직접 정의하지 않으려 한다.
- FE 컨벤션에서 `useQuery`·`useMutation`은 `features/*/api` 컴포저블에서만 호출하고, query key는 도메인 key 객체에서만 만들기로 했다.
- 오류 처리 규칙(ProblemDetail 해석, 네트워크 끊김과 시간 초과 구분, 4xx 재시도 안 함)은 우리 팀에만 있는 규칙이다.
- 인증은 JWT다. 401은 상태 코드만으로 일괄 처리하지 않고 API 규약의 인증 오류 코드별로 처리한다. Access 만료일 때만 재발급을 시도한다. Refresh 재사용 감지 시 해당 로그인 family를 종료한다([인증 설계](../design/auth.md)).
- 흔히 쓰는 타입 안전 클라이언트 openapi-fetch는 2025년 12월 메인테이너가 유지보수 모드로 전환했다.

## 결정

타입은 openapi-typescript로 생성하고, API 호출은 `shared/api/client.ts`의 axios 인스턴스로 한다.

- 생성한 `schema.d.ts`는 커밋하고, API를 추가하거나 바꾼 PR에서 함께 다시 생성한다.
- 인터셉터에서 Access 토큰을 붙인다. `AUTH_TOKEN_EXPIRED`이면 재발급 후 원래 요청을 1회 다시 보낸다. 동시에 발생한 만료 요청은 재발급 하나를 함께 기다린다. 로그인 실패·인증 누락·무효 토큰 등 다른 401의 처리는 [API 규약](../conventions/api.md)의 인증 오류 코드표를 따른다.
- 인터셉터는 ProblemDetail을 `ApiError`로, 네트워크 실패를 `NetworkError`로 바꾼다.

## 검토한 선택지

| 후보 | 장점 | 단점 |
| --- | --- | --- |
| **openapi-typescript + axios (채택)** | 401 재발급·재시도를 인터셉터로 구현하는 방식이 널리 쓰여 참고 자료가 많다. 타임아웃·업로드 진행률을 기본 제공한다. 팀이 이미 axios 인터셉터를 전제로 인증을 설계했다 | 의존성이 하나 늘어난다. URL과 응답 타입의 짝은 도메인 API 함수에서 직접 지정해야 한다 |
| openapi-typescript + 직접 만든 fetch 래퍼 | 런타임 의존성이 없다 | 재발급·재시도, 타임아웃, 2xx 외 응답 처리를 모두 직접 만들어야 한다. 인증 설계와 맞추려면 래퍼를 다시 설계해야 한다 |
| openapi-typescript + openapi-fetch | URL·파라미터·응답 타입을 자동으로 검사한다 | 유지보수 모드라 앞으로 업데이트가 없다. 재발급·오류 처리는 어차피 감싸야 한다 |
| Orval / Kubb | 타입, 호출 함수, TanStack Query 훅과 query key까지 생성한다 | 생성된 훅과 key가 FE 컨벤션(호출 위치, 도메인 key 객체)과 충돌한다. 생성 결과가 우리 구조를 정하게 된다 |

## 결과

- BE DTO가 바뀌면 `schema.d.ts`의 변경이 PR diff에 보이고, 영향받는 FE 코드는 `type-check`에서 걸린다.
- 토큰 처리, 오류 변환, 재시도 정책이 `client.ts`와 `QueryClient` 기본값 두 곳에 모인다.
- 동시 401 상황에서 재발급이 여러 번 나가 Rotation에 의해 강제 로그아웃되는 문제를 막는다.
- `shared/`가 `features/`를 import하지 않도록, 토큰 읽기·재발급·로그아웃 처리는 `configureAuth`로 주입한다.
- FE 타입 이름이 BE DTO 클래스 이름을 따라가므로, BE DTO 네이밍(`Request`/`Response` 접미사)이 함께 지켜져야 한다.

## 다시 검토할 조건

- URL과 응답 타입이 어긋나는 실수가 반복되면, 생성된 `paths` 타입으로 URL별 응답 타입을 검사하는 얇은 함수를 `http` 위에 추가한다.

## 변경 이력

- 2026-12-07: 보완. 호출 주소가 생성된 `paths`에 그 메서드로 있는지 검사하는 `apiPath`를 처음부터 둔다([FE 규약](../conventions/frontend.md) 6번). 응답 형태는 그대로이고 경로만 바뀐 경우를 `type-check`로 찾기 위해서다. URL별 응답 타입까지 묶어 검사하는 함수는 '다시 검토할 조건' 그대로 두고, 결정(openapi-typescript + axios)은 바뀌지 않는다

- 2026-12-05: 401을 일괄 재발급하지 않고 API 오류 코드별로 처리하도록 명확화.

- 2026-12-05: Refresh 재사용 시 폐기 범위를 인증 설계에 맞춰 해당 로그인 family로 정리.

- 2026-12-03: 노션에서 레포로 옮김. 머리말 형식을 맞춤
- 2026-12-06: 기준선 이전 결정 변경. 이전: 401이면 일괄 재발급 후 1회 재요청, 재사용 시 그 회원의 토큰 전부 만료. 현재: `AUTH_TOKEN_EXPIRED`일 때만 재발급하고 다른 401은 API 규약의 인증 오류 코드표를 따르며, 재사용 시 해당 로그인 family만 종료한다. 이유: 로그인 실패·무효 토큰까지 재발급을 시도하지 않고 ADR 0009와 맞추기 위해서다
