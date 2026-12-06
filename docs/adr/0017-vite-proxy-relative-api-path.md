# 0017. 개발 환경 연결 : Vite 프록시 + /api 상대 경로

- 상태: Accepted
- 날짜: 2026-11-30
- 영역: FE
- 담당: 윤예진
- 관련: ADR 0009
- 참고: https://vite.dev/config/server-options#server-proxy

> 원본: 노션 「개발 환경 연결 Vite 프록시 + api 상대 경로」 (2026-12-03 내보내기에서 이전)

## 맥락

- 로컬에서 FE는 Vite 개발 서버, BE는 Spring Boot(`localhost:8080`)로 따로 뛴다. 포트가 달라 브라우저 기준으로 다른 출처다.
- 배포 환경에서는 Nginx가 Vue 정적 파일과 `/api`를 같은 도메인으로 내보낸다. 즉 배포에서는 FE와 API가 같은 출처다.
- Refresh 토큰은 HttpOnly 쿠키(`Path=/api/v1/auth`)로 주고받는다. ([인증 : JWT + Refresh 토큰 DB 저장 + Rotation](0009-jwt-refresh-token-rotation.md))
- FE가 `localhost:8080`을 직접 호출하면 다른 출처 요청이 되어, 쿠키를 주고받으려면 FE의 `withCredentials`와 BE의 CORS 자격 증명 허용 설정이 필요하다. 이 설정은 배포 환경에서는 필요 없어 개발과 배포의 동작이 달라진다.

## 결정

로컬 개발에서는 Vite 개발 서버의 프록시로 `/api` 요청을 Spring Boot에 넘긴다. FE는 어느 환경에서든 `/api` 상대 경로로만 호출한다.

- axios 인스턴스에는 `baseURL`을 설정하지 않는다. 각 API 요청에 `/api/v1/...` 전체 상대 경로를 명시하고, 코드에 `localhost:8080` 같은 절대 주소를 적지 않는다([FE 규약](../conventions/frontend.md)). 예: `http.get("/api/v1/etfs")`는 프록시에서 같은 경로로 BE에 전달된다.
- 프록시 설정은 `vite.config.ts` 한 곳에서만 관리한다. 로컬 공유 링크 `/share/{code}`도 BE로 전달하고 FE 공유 화면 `/test/shared/{code}`는 FE가 처리한다(MVP-T09).
- BE는 개발용 CORS 허용 설정을 두지 않는다.

## 검토한 선택지

| 후보 | 장점 | 단점 |
| --- | --- | --- |
| **Vite 프록시 + `/api` 상대 경로 (채택)** | 개발과 배포 모두 같은 출처라 쿠키·인증 동작이 같다. CORS 설정이 필요 없다. 환경별 API 주소를 따로 관리하지 않아도 된다 | Vite 개발 서버를 거쳐야 하므로, 프록시를 설정하지 않은 환경에서는 호출이 실패한다 |
| `localhost:8080` 직접 호출 + CORS 허용 | 프록시 없이 바로 호출한다 | 쿠키를 주고받으려면 `withCredentials`와 CORS 자격 증명 설정이 필요하다. 배포에는 없는 설정이라 개발에서만 생기는 문제가 생긴다. API 주소를 환경별로 나눠 관리해야 한다 |
| 로컬에도 Nginx 구성 (docker-compose) | 배포 환경과 가장 비슷하다 | 개발자마다 설정할 것이 늘고, Vite의 HMR까지 프록시하려면 설정이 복잡하다 |
| Spring Boot가 FE 빌드 결과도 서빙 | 출처가 하나다 | FE를 고칠 때마다 다시 빌드해야 해서 개발 속도가 느리다 |

## 결과

- 로컬에서 로그인·재발급이 되면 배포에서도 같은 방식으로 동작한다. 개발 환경에서만 나는 인증 문제가 줄어든다.
- BE에 CORS 설정이 없어, 허용 도메인을 잘못 열어 두는 일이 없다.
- 개발 중 공유가 필요하면 ngrok으로 Vite 개발 서버를 열면 `/api`도 함께 프록시된다.
- BE만 따로 확인할 때(API 문서 화면 등)는 `localhost:8080`에 직접 접속해도 된다. 일반 API는 쿠키가 아닌 `Authorization` 헤더로 인증하기 때문이다.

## 다시 검토할 조건

- FE와 API를 다른 도메인으로 배포하게 되면, 쿠키 속성(`SameSite`)과 CORS 설정을 함께 다시 정한다.
- 모바일 앱 등 브라우저가 아닌 클라이언트가 생기면 CORS와 토큰 전달 방식을 다시 검토한다.

## 변경 이력

- 2026-11-30: 초안 작성
- 2026-12-03: 노션에서 레포로 옮김. 머리말 형식을 맞춤
- 2026-12-06: 상태를 Accepted로 바꿈(ADR 0007 Nginx 같은 출처 배포, Refresh 쿠키 경로와 맞음)
- 2026-12-06: 기준선 이전 결정 변경. 이전: axios 기본 경로 `/api`. 현재: `baseURL`을 두지 않고 요청마다 `/api/v1/...` 전체 상대 경로를 쓰며, 로컬 `/share/{code}`도 BE로 프록시한다. 이유: API 경로에 버전이 들어가고 공유 링크를 BE가 처리하기 때문이다(FE 규약, MVP-T09)
