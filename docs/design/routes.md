# 화면·라우트 대응표

사용자가 브라우저 주소창에서 보는 화면 주소를 한곳에 모은다. 화면마다 누가 처리하는지, 누가 들어올 수 있는지, 로그인 뒤 어디로 돌아오는지를 적는다. FE 라우터, BE 보안 설정, Vite 프록시·Nginx 규칙이 이 표에서 나온다.

- API 주소(`/api/v1/...`)와 요청·응답 형식은 이 문서가 아니라 코드에서 만든 API 명세가 원본이다([ADR 0010](../adr/0010-code-first-api-spec.md)). 이 문서에는 브라우저가 BE로 직접 들어가는 주소만 함께 적는다.
- 이 문서의 '회원' 권한은 화면에 들어가는 것을 막는 FE 규칙이다. 데이터 보호는 API 쪽 인증이 맡는다([API 규약](../conventions/api.md) 9절).
- 화면을 더하거나 주소를 바꾸면 이 표를 먼저 고친다.

## 1. 화면 목록

권한: **공개**는 누구나, **회원**은 로그인해야 들어온다, **비회원**은 로그인하지 않았을 때 쓰는 화면이다, **시스템**은 사용자가 아니라 외부 서버나 리다이렉트가 부른다.

| 화면 | 주소 | 처리 | 권한 | 로그인 뒤 돌아올 곳·이어서 할 일 | 요구사항 |
| --- | --- | --- | --- | --- | --- |
| 홈·ETF 목록(검색 포함) | `/` (`?q=…&sort=…`) | FE | 공개. 로그인하면 개인화 | 같은 화면. 검색어·정렬·스크롤 위치를 유지한다 | MVP-L01·L08·S02, [ADR 0004](../adr/0004-search-narrows-general-list.md) |
| ETF 상세 | `/etf/{종목코드}` | FE | 공개. 관심 등록·평가는 회원 | 같은 ETF. 평가는 이어서 반영하고, 관심 ETF는 자동 등록하지 않는다 | MVP-D01·D08·W01 |
| 투자 스타일 테스트 | `/test` | FE | 공개 | - | MVP-T01~T04 |
| 테스트 결과 | `/test/result` | FE | 공개. 회원은 계정 결과, 비회원은 같은 탭에 보관한 결과를 읽는다 | 결과 저장 선택(MVP-T12 보충)을 마친 뒤 같은 화면 | MVP-T05·T06 |
| 공유 링크 | `/share/{code}` | **BE** | 공개 | - (유형별 OG 메타 HTML을 내려준 뒤 공유 화면으로 넘긴다) | MVP-T08·T09 |
| 공유 화면 | `/test/shared/{code}` (`?period=…&topic=…&ref=…`) | FE | 공개 | - | MVP-T09 |
| 관심 ETF | `/interest-etfs` | FE | 회원 | 이 페이지 | MVP-W03 |
| 내 정보 | `/me` | FE | 회원 | 이 페이지 | MVP-A05 |
| 커뮤니티 목록 | `/community` (`?page=N`) | FE | 공개 | 같은 페이지 | MVP-C01 |
| 커뮤니티 글 | `/community/{글 ID}` | FE | 공개. 댓글 작성은 회원 | 같은 글. 쓰던 댓글은 이어가지 않는다 | MVP-C02·C06·C07 |
| 글쓰기 | `/community/new` | FE | 회원 | 글쓰기 화면 | MVP-C03 |
| 글 수정 | `/community/{글 ID}/edit` | FE | 회원(작성자 본인) | 같은 글의 수정 화면. 본인이 아니면 글 화면으로 보낸다 | MVP-C04 |
| 로그인 | `/login` | FE | 비회원 | 돌아갈 곳. 없으면 `/` | MVP-A02·A03 |
| 이메일 가입 | `/signup` | FE | 비회원 | 돌아갈 곳. 없으면 `/` | MVP-A01·A03 |
| 카카오 가입 동의 | `/signup/kakao` | FE | 가입용 쿠키가 있을 때만. 없거나 만료되면 `/login` | 돌아갈 곳. 없으면 `/` | MVP-A01 |
| 비밀번호 찾기 | `/password/forgot` | FE | 공개 | - | MVP-A04 |
| 비밀번호 재설정 | `/password/reset` (`?token=…`) | FE | 공개 | 재설정 뒤 `/login`('새 비밀번호로 로그인해 주세요') | MVP-A04 |
| 카카오 로그인 시작 | `/api/v1/auth/oauth2/authorization/kakao` | **BE** | 시스템 | - | MVP-A02 |
| 카카오 로그인 콜백 | `/api/v1/auth/login/oauth2/code/kakao` → `/auth/callback` | **BE** → FE | 시스템 | 돌아갈 곳. 처음 가입이면 `/signup/kakao` | MVP-A01·A02, [auth.md](auth.md) 04절 |
| 카카오 연결 끊기 알림 | `/api/v1/auth/kakao/unlink-callback` | **BE** | 시스템(카카오 서버) | - | MVP-A06 |
| 없는 주소 | 위에 없는 모든 주소 | FE | 공개 | - | [design-system.md](design-system.md) `NotFoundPage` |

## 2. 공통 규칙

- **돌아갈 곳**: FE가 sessionStorage에 보관한다(`returnTo`, [auth.md](auth.md) 카카오 로그인). 회원 화면에 비회원이 들어오면 `/login`으로 보내고 그 화면을 돌아갈 곳으로 둔다. 로그인 화면에 바로 들어왔으면 `/`로 간다. 서비스 밖 주소로는 돌려보내지 않는다(MVP-A03).
- **이미 로그인한 사용자**가 `/login`, `/signup`, `/signup/kakao`에 들어오면 `/`로 보낸다.
- **BE가 처리하는 주소**는 `/api`와 `/share` 두 갈래뿐이다. 로컬은 Vite 프록시([ADR 0017](../adr/0017-vite-proxy-relative-api-path.md)), 시연은 Nginx가 이 두 갈래를 BE로 넘기고 나머지는 FE의 `index.html`을 돌려준다.
- 없는 ETF·없는 글처럼 주소 형식은 맞지만 대상이 없으면 각 화면이 안내 후 목록으로 보낸다(MVP-D01·C02). `NotFoundPage`는 위 표에 없는 주소만 맡는다.

## 변경 이력

- 2026-12-07: 작성. API 규약 9절, MVP-A03·T09, ADR 0017에 흩어진 주소를 모으고, 주소가 없던 화면(테스트 결과, 관심 ETF, 내 정보, 글쓰기·수정, 로그인·가입, 비밀번호 찾기·재설정)의 주소를 정했다.
