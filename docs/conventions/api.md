# API 규약

> 원본: 노션 「API 규약」 (2026-12-03 내보내기에서 이전)

> FE·BE가 반드시 똑같이 지키는 약속이다. 모든 API에 공통으로 적용하고, 개별 API의 요청·응답은 API 명세(Swagger)에 적는다.
결정 이유는 기술 결정(ADR)에 따로 적고, 여기에는 링크만 건다.

## 1. URL·메서드

- 모든 API는 `/api/v1`로 시작한다. 인증 API도 같다. (`/api/v1/auth/...`)
- 지금은 v1만 쓴다. FE·BE를 함께 배포해 API와 사용처를 한 번에 바꿀 수 있으므로, 따로 배포되는 클라이언트(모바일 앱 등)가 생기기 전까지 v2를 만들지 않는다.
- 리소스 이름은 복수 명사로 쓰고, 여러 단어면 kebab-case로 쓴다. (`/etfs`, `/risk-profiles`)
- URL에 동사를 넣지 않는다. 어떤 동작인지는 HTTP 메서드로 나타낸다.
- 리소스 식별자는 경로에, 조회 조건은 쿼리 파라미터에 둔다. 쿼리 파라미터 이름은 camelCase로 쓴다.
- 로그인한 사용자 본인의 리소스는 `me`로 나타낸다. (`/members/me/interest-etfs`)

| 메서드 | 용도 | 예시 |
| --- | --- | --- |
| `GET` | 조회 | `GET /api/v1/etfs/000000` |
| `POST` | 생성 | `POST /api/v1/posts` |
| `PATCH` | 일부 수정 | `PATCH /api/v1/members/me` |
| `PUT` | 멱등 추가·전체 교체 | `PUT /api/v1/members/me/interest-etfs/000000` |
| `DELETE` | 삭제 | `DELETE /api/v1/members/me/interest-etfs/000000` |

- `PUT`은 리소스 전체를 교체할 때와, 경로로 식별되는 항목을 멱등하게 추가할 때(이미 있어도 성공, 예: 관심 ETF 추가 MVP-W01)만 쓴다.
- ETF는 종목코드(`ticker`)로 식별한다.

## 2. 요청·응답 공통

- 요청과 응답 본문은 JSON으로 주고받는다. 필드 이름은 camelCase로 쓰고, 도메인 용어의 표기는 [용어집](../../GLOSSARY.md)을 따른다.
- 성공 응답은 `{ success, data }` 같은 공통 래퍼로 감싸지 않는다. 성공인지 실패인지는 HTTP 상태 코드로 판단한다. → [API 성공 응답 : 공통 래퍼 없이 반환](../adr/0011-no-success-response-wrapper.md)
- 인증이 필요한 API는 `Authorization: Bearer {Access 토큰}` 헤더로 호출한다. 자세한 규칙은 9번을 따른다.
- FE는 API를 `/api`로 시작하는 상대 경로로 호출한다. 로컬은 Vite 프록시, 배포는 Nginx가 BE로 넘긴다.
- 단건 조회는 객체를 그대로 반환한다.
- 목록은 배열을 최상위에 두지 않고 `items`로 감싼다. 페이지가 없는 목록도 같다. 나중에 메타 정보를 추가해도 응답 구조가 깨지지 않게 하기 위해서다.

```json
// GET /api/v1/etfs/000000
{ "ticker": "000000", "name": "테스트ETF", "issuer": "테스트운용", "missingReasons": {} }

// GET /api/v1/members/me/interest-etfs
{ "items": [ { "ticker": "000000", "name": "테스트ETF", "addedAt": "2026-12-03T09:00:00+09:00", "missingReasons": {} } ] }
```

## 3. 목록·페이지네이션

목록은 화면이 넘기는 방식에 따라 '무한 스크롤 목록'과 '페이지 번호 목록'으로 나눈다. 아래 공통 규칙은 둘 다 따르고, 방식별 규칙은 해당 절을 따른다.

| 방식 | 지금 쓰는 곳 | 고유 키 |
| --- | --- | --- |
| 무한 스크롤 목록 | ETF 일반 목록(검색 중 목록 포함, MVP-L01·L02·L08·S02) | `ticker` |
| 페이지 번호 목록 | 커뮤니티 게시글 목록(MVP-C01) | 글 ID |

### 공통

- 페이지네이션은 `page`, `size` 쿼리 파라미터로 요청한다. `page`는 0부터 시작한다. → [목록 페이지네이션 : page/size 방식](../adr/0013-page-size-pagination.md)
- `size`의 기본값은 20, 최댓값은 100이다. 최댓값을 넘기면 400을 반환한다. 화면마다 쓰는 크기는 기능 명세를 따른다.
- 정렬은 기본적으로 `sort=필드,방향` 형식으로 요청한다. (`sort=netAssets,desc`) 검색 중 관련도순은 예외로 `sort=relevance`를 사용한다([ADR 0004](../adr/0004-search-narrows-general-list.md)).
- 정렬 기준값이 `null`인 항목은 정렬 방향과 관계없이 값이 있는 항목 뒤에 둔다.
- 서버는 정렬 기준 마지막에 항상 그 목록의 고유 키(위 표)를 덧붙인다. 정렬값이 같은 항목끼리 순서가 바뀌어 중복이나 누락이 생기지 않게 하기 위해서다.
- 응답은 `items`와 `page` 객체(`number`, `size`, `hasNext`, `totalCount`)를 담는다.

```json
// GET /api/v1/etfs?page=0&size=20&sort=netAssets,desc
{
  "items": [ ... ],
  "baseDate": "2026-12-03",
  "page": { "number": 0, "size": 20, "hasNext": true, "totalCount": 1012 }
}
```

- 결과가 없으면 `items: []`로 반환한다. 범위를 넘은 `page`도 같다. `null`이나 404로 반환하지 않는다.

### 무한 스크롤 목록

- FE는 `hasNext`가 거짓이면 다음 페이지를 요청하지 않는다.
- FE는 무한 스크롤로 받은 목록을 고유 키(`ticker`) 기준으로 중복 제거한다.
- ETF 목록은 아래 기준일 확인을 따른다.
- ETF 소식의 전체 소식(UPD-04)은 이 목록이 아니다. 최근 7일 소식을 한 응답에 모두 담고 `page`를 쓰지 않는다. [더 보기]는 FE가 받은 목록을 10줄씩 펼친다. 페이지로 나누면 펼치는 사이에 소식이 숨겨지거나 더해질 때 줄이 밀려 빠지고, 주 묶음이 다시 받은 페이지에서 다른 모양으로 올 수 있기 때문이다. 7일로 범위가 묶여 있어 한 번에 받는다([ADR 0013](../adr/0013-page-size-pagination.md)의 예외).

#### 기준일 확인

- 목록 응답에 종가 스냅샷 기준일 `baseDate`를 담는다.
- FE는 두 번째 페이지부터 첫 페이지에서 받은 `baseDate`를 쿼리 파라미터로 함께 보낸다. (`GET /api/v1/etfs?page=1&size=20&sort=netAssets,desc&baseDate=2026-12-03`)
- 서버 기준일과 다르면 409 `ETF_LIST_BASE_DATE_CHANGED`를 반환한다. 항목은 담지 않는다.
- FE는 보이는 목록을 그대로 두고 더 붙이지 않으며 '새 종가가 나왔어요 · 새로 보기'를 띄운다. 4xx이므로 자동으로 다시 요청하지 않는다. → [ADR 0013](../adr/0013-page-size-pagination.md) 보완 절

### 페이지 번호 목록

- 화면 URL의 페이지 번호는 1부터 시작하고, API의 `page`는 0부터다. FE가 `page = 화면 번호 − 1`로 바꿔 요청한다. 1보다 작거나 숫자가 아닌 화면 번호는 1페이지로 본다.
- 페이지 번호 줄은 응답의 `totalCount`와 `size`로 계산한다.
- 이어 붙이지 않으므로 중복 제거와 기준일 확인을 하지 않는다. 페이지를 넘기는 사이에 항목이 추가·삭제돼 한 칸씩 밀리는 것은 허용한다.
- 뒤로 가기는 URL의 페이지 번호로 다시 조회한다.
- 커뮤니티 게시글은 작성 시각 내림차순, 같으면 글 ID 내림차순이다. 한 페이지 10개(`size=10`)다(MVP-C01). 회원 페이지의 글 목록(MVP-C17)과 팔로잉 탭(MVP-C20)도 같다.
- 팔로워·팔로잉 목록은 팔로우한 시각 내림차순, 같으면 회원 ID 내림차순이다. 한 페이지 20개(`size=20`)다(MVP-C19).

```json
// 화면 /community?page=2
// GET /api/v1/posts?page=1&size=10  (경로는 예시. 실제 경로는 구현 이슈에서 정한다)
{
  "items": [ ... ],
  "page": { "number": 1, "size": 10, "hasNext": true, "totalCount": 57 }
}
```

## 4. 데이터 표현

### 누락값

- 값이 없으면 필드를 생략하지 않고 `null`로 내려준다. 필드가 아예 없으면 FE는 값이 없는 건지 서버가 빠뜨린 건지 구분할 수 없다.
- 값이 없는 것을 `0`, 빈 문자열, `-` 같은 값으로 대신하지 않는다. 0과 데이터 없음은 다른 뜻이다.
- 빈 목록은 `null`이 아니라 `[]`로 내려준다. 단 외부 출처에서 받은 목록 값은 '확인된 없음'일 때만 `[]`이고, 의미를 확인하지 못했으면 `null`이다([필드 매핑의 공통 결측 규칙](../data/field-mapping.md#공통-결측-규칙)).
- 결측 사유는 BE가 판정해 `missingReasons`에 담는다. FE는 사유를 판정하지 않고 표시만 한다([FE 규약](frontend.md) 빈 값·누락값 표시). → [ADR 0027](../adr/0027-missing-reasons-map.md)
  - ETF 데이터를 담는 객체(목록 항목, 추천 카드, 상세)에는 `missingReasons`를 항상 둔다. 사유가 있는 결측이 없으면 `{}`다.
  - 키는 그 객체 안에서 `null`인 필드의 경로를 점(`.`)으로 이은 문자열이다(`"risk.level"`). 값은 `UNDISCLOSED`(미공개), `NOT_APPLICABLE`(해당 없음), `CHECKING`(확인 중) 중 하나다.
  - `null`인데 맵에 키가 없으면 미확인이다. 미확인은 맵에 넣지 않는다.
  - BE는 키를 필드 경로 상수로 관리한다. 필드 이름이나 위치를 바꾸면 키도 같은 PR에서 바꾼다(문자열이라 `type-check`가 잡지 못한다).

```json
{
  "ticker": "000000",
  "region": null,
  "risk": { "level": null, "baseDate": "2026-12-04", "source": "SERVICE" },
  "returns": { "threeMonth": null, "oneYear": 0.12 },
  "missingReasons": {
    "region": "NOT_APPLICABLE",
    "risk.level": "CHECKING"
  }
}
```

- 위 예에서 `returns.threeMonth`는 맵에 없으므로 미확인이다.

### 날짜·시각

- 날짜는 `YYYY-MM-DD`로 쓴다. (`"2026-11-27"`)
- 시각은 ISO 8601 형식에 타임존 오프셋을 붙여 쓴다. (`"2026-11-30T09:00:00+09:00"`)
- 타임존이 없는 시각 문자열은 쓰지 않는다.

### 비율

- 수익률, 보수, 괴리율 같은 비율은 소수로 내려준다. 0.45%는 `0.0045`다. 계산에 쓰는 원본 값은 BE가, 표시 형식은 FE가 맡아서 화면마다 ×100을 할지 말지 달라지는 실수를 막는다.
- 퍼센트로 바꿔 표시하는 일은 FE의 `shared/format`에서만 한다.

### 금액

- 금액은 원(KRW) 단위 숫자로 내려준다. 다른 통화가 필요하면 `currency` 필드를 함께 둔다.
- BE는 금액과 비율을 `BigDecimal`로 처리하고, `float`과 `double`을 쓰지 않는다.
- 순자산총액은 조 단위라도 JS가 숫자를 정확히 표현할 수 있는 범위(약 9천조) 안에 있으므로 JSON 숫자로 내려준다.

### 기준일·출처

- ETF 데이터는 기준일(`baseDate`)과 출처(`source`)가 같은 값끼리 묶어서 내려준다. 가격과 보수처럼 기준일이 다를 수 있는 값을 하나의 기준일로 표시하지 않는다.
- `source`는 상태값 규칙대로 코드로 내려준다. (`KRX`, `ETFRO`, `SERVICE`(서비스 산출값)) 화면 출처 문구('한국거래소 통계정보', '제로인(ETFro)')는 FE가 매핑한다.

```json
{
  "ticker": "000000",
  "price": {
    "close": 10234.5,
    "nav": 10230.12,
    "baseDate": "2026-11-27",
    "source": "KRX"
  },
  "cost": {
    "totalFeeRate": 0.0015,
    "totalExpenseRatio": null,
    "baseDate": "2026-10-31",
    "source": "ETFRO"
  },
  "missingReasons": {}
}
```

### 상태값

- 상태처럼 정해진 값만 오는 필드는 UPPER_SNAKE_CASE 문자열로 쓴다. (`"LISTED"`, `"DELISTED"`)
- 숫자 코드(`1`, `2`)로 상태를 나타내지 않는다.

### 필드의 뜻

- 한 번 정한 필드의 뜻은 바꾸지 않는다. 뜻이 달라지면 새 필드를 만든다. (`returnRate`가 1년 수익률이었다면 3개월 수익률은 `returnRate3m`) 이름과 타입이 그대로면 `type-check`가 잡지 못하기 때문이다.

## 5. HTTP 상태 코드

| 상태 | 쓰는 경우 |
| --- | --- |
| `200 OK` | 조회·수정 성공 |
| `201 Created` | 생성 성공. 생성된 리소스를 본문에 담는다 |
| `202 Accepted` | 요청을 접수하고 처리는 뒤에서 한다. 지금은 배치 수동 실행 요청만 쓴다 |
| `204 No Content` | 삭제 성공. 본문 없음 |
| `400 Bad Request` | 요청 형식 오류, 입력값 검증 실패 |
| `401 Unauthorized` | 로그인이 필요하거나 인증 정보가 유효하지 않음 |
| `403 Forbidden` | 로그인했지만 권한이 없음 |
| `404 Not Found` | 리소스가 없음 |
| `409 Conflict` | 현재 상태와 충돌 (이미 가입된 이메일) |
| `500 Internal Server Error` | 예상하지 못한 서버 오류 |
| `502 Bad Gateway` | 외부 서비스(데이터 출처, AI API) 호출 실패 |

- 검증 오류에 `422`를 쓰지 않고 `400`으로 통일한다.
- 오류를 `200`과 본문의 실패 표시로 내려주지 않는다.
- FE는 4xx는 다시 요청하지 않고, 5xx와 네트워크 오류만 1회 다시 요청한다. 단, `AUTH_TOKEN_EXPIRED`·`AUTH_REFRESH_RETRY`는 예외로 9번의 재발급 흐름을 따른다. ([FE](frontend.md) 컨벤션 7번)

커뮤니티 제목·본문·댓글의 공백 처리와 글자 수 검증은 [커뮤니티 요구사항의 공통 규칙](../requirements/community.md#mvp-c03c04c07c08-공통-글자-수와-공백-처리)을 따르며 FE와 BE가 동일하게 적용한다.

## 6. 오류 응답

- 오류 응답은 RFC 9457 Problem Details 형식을 따르고, `code`와 `errors` 필드를 확장해서 쓴다. → [API 오류 응답 : RFC 9457 Problem Details + 문자열 오류 코드](../adr/0012-rfc9457-problem-details.md)
- `Content-Type`은 `application/problem+json`이다.
- BE는 Spring의 `ProblemDetail`로 오류 응답을 만든다.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "요청한 값이 올바르지 않습니다.",
  "instance": "/api/v1/auth/signup",
  "code": "INVALID_INPUT",
  "errors": [
    { "field": "email", "code": "INVALID_FORMAT", "reason": "이메일 형식이 아닙니다." }
  ]
}
```

| 필드 | 설명 |
| --- | --- |
| `type`, `title`, `status`, `instance` | RFC 9457 표준 필드. `type`은 `about:blank`로 둔다 |
| `detail` | 개발자가 원인을 파악하기 위한 설명. FE는 화면에 그대로 띄우지 않는다 |
| `code` | 오류 코드. FE는 이 값으로 사용자 메시지를 정한다 (`shared/api/errorMessages.ts`) |
| `errors` | 필드별 검증 오류 목록. 항상 포함하고, 없으면 `[]`다 |

- `errors`의 각 항목은 `field`, `code`, `reason`을 가진다. FE는 `code`로 메시지를 정해 해당 입력 필드 아래에 표시한다.
- `errors`에 사용자가 입력한 값을 다시 담지 않는다. 비밀번호 같은 민감정보가 응답과 로그에 남을 수 있기 때문이다.
- 500 오류의 `detail`은 고정 문구로 둔다. 예외 메시지, 스택 트레이스, SQL 같은 내부 정보를 담지 않는다.
- 인증·인가 오류(401, 403)도 같은 형식으로 반환한다. BE는 Spring Security의 인증·인가 실패 핸들러에서 따로 처리한다. ([BE](backend.md) 컨벤션 6번)

## 7. 오류 코드

- 오류 코드는 UPPER_SNAKE_CASE 문자열로 쓴다. 숫자 코드를 쓰지 않는다.
- 도메인 오류는 `도메인_상황` 형식으로 쓴다. (`ETF_NOT_FOUND`, `MEMBER_EMAIL_DUPLICATED`)
- 여러 도메인에서 쓰는 공통 오류는 접두사 없이 쓴다.
- 한 번 정한 코드의 의미는 바꾸지 않는다. 의미가 달라지면 새 코드를 만든다.
- 코드를 추가하거나 바꾸면 API 명세와 FE `errorMessages.ts`를 함께 갱신한다.

### 공통 오류 코드

| 코드 | 상태 | 상황 |
| --- | --- | --- |
| `INVALID_INPUT` | 400 | 입력값 검증 실패. `errors`에 필드별 내용을 담는다 |
| `MALFORMED_REQUEST` | 400 | JSON 형식 오류, 파라미터 타입 불일치 |
| `UNAUTHORIZED` | 401 | 로그인이 필요한 API를 인증 정보 없이 호출. 토큰 만료·위조는 아래 인증 오류 코드를 쓴다 |
| `FORBIDDEN` | 403 | 권한 없음 |
| `RESOURCE_NOT_FOUND` | 404 | 존재하지 않는 URL |
| `METHOD_NOT_ALLOWED` | 405 | 지원하지 않는 HTTP 메서드 |
| `TOO_MANY_REQUESTS` | 429 | 정해진 간격보다 자주 요청함(이메일 인증 코드 1분 간격 등). 비밀번호 재설정 메일 요청은 가입 여부를 드러내지 않도록 1분 안에 다시 요청해도 쓰지 않는다(MVP-A04). 본문 `retryAfterSeconds`와 `Retry-After` 헤더에 남은 초를 담는다 |
| `EXTERNAL_SERVICE_ERROR` | 502 | 외부 데이터 출처, AI API 호출 실패 |
| `INTERNAL_ERROR` | 500 | 예상하지 못한 서버 오류 |

### 인증 오류 코드

FE가 재발급할지, 로그아웃할지 구분할 수 있도록 401을 나눠 쓴다. 처리 흐름은 9번을 따른다.

| 코드 | 상태 | 상황 | FE 처리 |
| --- | --- | --- | --- |
| `AUTH_TOKEN_EXPIRED` | 401 | Access 토큰 만료 | 재발급 후 원래 요청 재시도 |
| `AUTH_TOKEN_INVALID` | 401 | 서명·형식이 올바르지 않거나 회원·로그인 family가 유효하지 않은 Access 토큰 | 로그아웃 |
| `AUTH_REFRESH_INVALID` | 401 | Refresh 토큰이 없거나 만료됐거나, 종료된 family의 Refresh | 로그아웃 (앱 시작 시에는 비로그인 상태로 시작) |
| `AUTH_REFRESH_RETRY` | 401 | 동시에 들어온 재발급 요청 | 재발급을 한 번 더 시도 |
| `AUTH_REFRESH_REUSED` | 401 | 이미 사용한 Refresh 토큰 재사용(탈취 의심) | 로그아웃 + 다시 로그인 안내 |
| `AUTH_LOGIN_FAILED` | 401 | 이메일 또는 비밀번호 불일치. 어느 쪽이 틀렸는지는 구분하지 않는다 | 입력 화면에 안내 |
| `AUTH_LOGIN_LOCKED` | 429 | 같은 이메일로 5번 연속 실패해 10분 동안 잠김(MVP-A02). 탈퇴 확인 비밀번호 실패도 합쳐 센다(MVP-A06). 가입하지 않은 이메일도 같은 규칙으로 잠긴다 | '로그인 시도가 많아요. 10분 뒤 다시 시도해 주세요' 안내 |
| `AUTH_OAUTH_FAILED` | 401 | 카카오 로그인 실패. 콜백에서 실패하면 FE 로그인 화면으로 리다이렉트할 때 쿼리로 전달하고, 로그인 마무리 요청(`POST /api/v1/auth/kakao/login`)이 실패하면 응답 본문에 담는다. 사용자가 카카오 인증 화면에서 취소한 경우는 코드 없이 로그인 화면으로 보낸다 | 로그인 화면에 '카카오 로그인을 완료하지 못했어요. 다시 시도해 주세요' 안내 |

- 로그인이 필요한 API를 토큰 없이 호출하면 `UNAUTHORIZED`, 권한이 없으면 `FORBIDDEN`, 이미 가입된 이메일은 `MEMBER_EMAIL_DUPLICATED`를 쓴다

### 필드 검증 오류 코드 (`errors[].code`)

| 코드 | 상황 |
| --- | --- |
| `REQUIRED` | 필수값 누락 |
| `INVALID_FORMAT` | 형식 오류 (이메일 등) |
| `TOO_SHORT` / `TOO_LONG` | 길이 범위를 벗어남 |
| `OUT_OF_RANGE` | 숫자 범위를 벗어남 |
| `ETF_NOT_SELECTABLE` | 새로 고를 수 없는 ETF(없는 종목코드 또는 상장폐지). 커뮤니티 글의 ETF 태그(`etfTicker`)에 쓴다(MVP-C03·C04). 수정 때 기존 태그를 그대로 두는 경우는 해당하지 않는다 |

### 도메인 오류 코드

- 도메인 오류 코드는 기능을 구현하면서 추가하고, API 명세에 기록한다.

| 코드 | 상태 | 상황 |
| --- | --- | --- |
| `ETF_NOT_FOUND` | 404 | 해당 종목코드의 ETF가 없음 |
| `ETF_LIST_BASE_DATE_CHANGED` | 409 | 목록 다음 페이지 요청의 `baseDate`가 서버 기준일과 다름(새 종가 반영됨, MVP-L01·L08·S02) |
| `ETF_SEARCH_INTERPRETATION_CHANGED` | 409 | 자연어 검색 다음 페이지·조건 빼기·정렬 변경 요청의 `interpretationKey`가 서버의 해석 결과나 임베딩 인덱스 버전과 다름(MVP-L10) |
| `ETF_DELISTED` | 409 | 상장폐지 ETF에 평가를 남기거나 취소함(MVP-D08). `NONE`도 거절하고 기존 평가 행은 그대로 둔다 |
| `MEMBER_EMAIL_DUPLICATED` | 409 | 이미 가입된 이메일 |
| `MEMBER_NICKNAME_DUPLICATED` | 409 | 이미 쓰는 닉네임(영문 대소문자 무시, MVP-A01) |
| `MEMBER_KAKAO_ACCOUNT_DUPLICATED` | 409 | 같은 카카오 회원번호로 동시에 가입을 두 번 요청함(MVP-A01). 앞 요청이 이미 가입을 마쳤다 |
| `MEMBER_NOT_FOUND` | 404 | 인증은 통과했지만 회원이 없음(처리 중 탈퇴 등). 내 정보(MVP-A05). 회원 페이지·팔로워·팔로잉 목록·팔로우의 대상 회원이 없거나 탈퇴함(MVP-C17~C19). 팔로우 요청 중 대상이 탈퇴해 저장이 실패해도 같은 코드다 |
| `FOLLOW_SELF_NOT_ALLOWED` | 400 | 자기 자신을 팔로우하거나 언팔로우함(MVP-C18) |
| `MEMBER_WITHDRAWAL_PASSWORD_MISMATCH` | 400 | 이메일 회원 탈퇴의 확인 비밀번호가 맞지 않음(MVP-A06). 데이터와 로그인 상태는 그대로다. 비밀번호 누락·길이 초과는 `INVALID_INPUT`이다. 로그인 실패와 합쳐 센다(MVP-A02). 비밀번호를 확인한 뒤 삭제 전에 비밀번호가 바뀐 경우(재설정 등)도 이 코드다 |
| `MEMBER_WITHDRAWAL_LOCKED` | 429 | 같은 이메일로 로그인·탈퇴 확인을 합쳐 5번 연속 실패해 10분 동안 탈퇴 확인이 잠김(MVP-A06). 맞는 비밀번호도 거절하고 데이터와 로그인 상태는 그대로다. 로그인 잠금(`AUTH_LOGIN_LOCKED`)과 같은 잠금이지만 탈퇴 화면 문구가 달라 코드를 나눈다. FE는 '비밀번호를 여러 번 틀렸어요. 10분 뒤 다시 시도해 주세요'를 보여준다 |
| `AUTH_VERIFICATION_CODE_MISMATCH` | 400 | 이메일 인증 코드가 틀림(MVP-A01). 본문 `remainingAttempts`에 남은 횟수를 담는다 |
| `AUTH_VERIFICATION_CODE_EXPIRED` | 410 | 이메일 인증 코드가 만료됐거나, 5번 틀렸거나, 새 코드를 보내 무효거나, 이미 확인함(MVP-A01) |
| `AUTH_VERIFICATION_PROOF_EXPIRED` | 410 | 가입에 낸 이메일 인증 증표가 없거나, 만료됐거나, 이미 썼거나, 새 코드 발송으로 무효(MVP-A01). 이유를 구분하지 않는다 |
| `AUTH_PASSWORD_RESET_EXPIRED` | 410 | 비밀번호 재설정 링크가 없거나, 30분이 지났거나, 이미 썼거나, 새 요청으로 무효(MVP-A04). 이유를 구분하지 않는다 |
| `AUTH_KAKAO_SIGNUP_EXPIRED` | 410 | 카카오 가입용 쿠키가 없거나 만료됐거나, 다른 카카오 인증으로 바뀜(MVP-A01). FE는 로그인 화면으로 보내 카카오 로그인부터 다시 하게 한다 |
| `RISK_PROFILE_QUESTION_VERSION_CHANGED` | 409 | 제출의 문항 버전이 지금 문항 버전과 다름. 다시 테스트하도록 안내한다(MVP-T04 보충) |
| `RISK_PROFILE_ATTEMPT_CONFLICT` | 409 | 같은 시도 ID로 다른 답이 오거나 다른 제출자(다른 회원, 회원↔비회원)가 보냄. 첫 결과를 돌려주지 않는다(MVP-T04 보충) |
| `RISK_PROFILE_ATTEMPT_EXPIRED` | 410 | 첫 제출 뒤 24시간이 지난 시도의 재전송. 새 제출로 처리하지 않고 다시 테스트하도록 안내한다(MVP-T04 보충) |
| `RISK_PROFILE_RESULT_NOT_FOUND` | 404 | 회원 계정에 저장된 테스트 결과가 없음(`GET /api/v1/members/me/risk-profile-result`). FE는 오류 안내 없이 '테스트 결과 없음'으로 다룬다(MVP-T06·T12). 처리 중 탈퇴해 회원이 없으면 `MEMBER_NOT_FOUND`다 |
| `RISK_PROFILE_RESULT_VERSION_CHANGED` | 409 | 결과 이전(claim) 때 사용자가 확인한 계정 결과의 버전과 지금 버전이 다름(생김·바뀜·없어짐). 덮어쓰지 않는다. FE는 계정 결과를 다시 보여 주고 다시 묻는다(MVP-T12 보충 3) |
| `RISK_PROFILE_GUEST_RESULT_UNAVAILABLE` | 410 | 결과 이전(claim)할 수 없는 비회원 임시 결과: 없음, 만든 지 24시간 지남, 다른 계정이 이미 이전함. 이유를 구분하지 않는다. 확정 거부라 FE는 이전용 resultId를 지운다(MVP-T12 보충) |
| `UPDATE_NOT_FOUND` | 404 | ETF 소식의 소식이 없거나 숨김 처리됨, 또는 아직 화면에 보일 상태가 아님(해설 대기·수집만 함). 이유를 구분하지 않는다(UPD-05) |
| `INTEREST_ETF_LIMIT_EXCEEDED` | 409 | 관심 ETF 30개 초과(MVP-W01). 이미 담은 ETF를 다시 추가하는 것은 오류가 아니다(멱등) |
| `POST_NOT_FOUND` | 404 | 커뮤니티 글이 없거나 삭제됨. 삭제된 글의 댓글 작성·수정·삭제도 같은 코드다(MVP-C02, MVP-C05~C09 공통) |
| `COMMENT_NOT_FOUND` | 404 | 글은 있지만 그 글에 삭제되지 않은 해당 댓글이 없음: 없는 댓글, 이미 삭제한 댓글, 다른 글의 댓글(MVP-C08·C09). 글이 없거나 삭제됐으면 `POST_NOT_FOUND`가 먼저다. FE는 '찾을 수 없는 댓글이에요' 안내 뒤 댓글 목록을 다시 불러온다 |

## 8. API 만드는 방법

- API 명세는 코드에서 자동 생성하고, API는 구현 PR 하나로 만든다. 명세만 먼저 합의하는 PR을 따로 두지 않는다. → [API 명세 작성 방식 : 코드 우선 + 구현 PR 하나](../adr/0010-code-first-api-spec.md)

### 명세 단계

| 단계 | 시점 | 내용 | 위치 |
| --- | --- | --- | --- |
| API 목록 | 개발 착수 전에 전체를 잡고, 작업하면서 보완 | 메서드, URL, 한 줄 설명, 요구사항 ID | 이슈 초안·GitHub Issue 본문 ([issue-tracker.md](../agents/issue-tracker.md)). 담당자·상태는 Issue에서 본다 |
| 상세 명세 | 기능을 구현할 때 | 요청·응답 필드, 검증 조건, 오류 코드 | 구현 PR → Swagger UI |

- 이슈에는 API 목록만 적고, 요청·응답 필드를 따로 적지 않는다. 상세 명세는 Swagger UI에서 본다.

### 작업 순서

1. 기능을 API 하나씩으로 쪼갠다. API를 만들 때는 그 API를 쓰는 화면도 함께 만든다. (예: 관심 ETF는 목록 조회, 추가, 삭제로 나눈다)
2. 쪼갠 API를 API 목록에서 확인한다. 목록에 없거나 다르면 추가하거나 고치고, 상태를 `구현 중`으로 바꾼다.
3. BE를 만든다. 명세 어노테이션까지 같이 쓴다.
4. `npm run gen:api`로 타입을 만들고 FE를 만든다. 작업 중에 BE DTO를 바꾸면 그때마다 다시 돌린다.
5. PR을 올리기 직전에 `gen:api`를 한 번 더 돌려 `schema.d.ts`가 최신인지 확인한다. 다른 화면이 깨졌으면 같은 PR에서 고친다.
6. PR을 올리고 「🔌 API 변경」을 채운다. PR이 너무 커서 BE를 먼저 올리더라도 5번은 BE PR에서 한다.
7. 리뷰어는 「🔌 API 변경」 체크리스트와 DTO·`schema.d.ts`의 diff로 규약을 지켰는지 확인한다. 병합하면 API 목록의 상태를 `완료`로 바꾼다.

```java
// 명세 어노테이션 예시
@Operation(summary = "관심 ETF 추가")
@ApiResponse(responseCode = "200", description = "추가 성공 (이미 담겨 있어도 성공)")
@ApiResponse(responseCode = "409", description = "INTEREST_ETF_LIMIT_EXCEEDED")
@PutMapping("/api/v1/members/me/interest-etfs/{ticker}")
public ResponseEntity<InterestEtfResponse> add(@PathVariable String ticker) {
    return ResponseEntity.ok(interestEtfService.add(ticker));
}

record InterestEtfResponse(String ticker, String name, OffsetDateTime addedAt, Map<String, MissingReason> missingReasons) {}
```

### PR 체크리스트

API를 추가하거나 바꾼 PR은 [PR 템플릿](../../.github/pull_request_template.md)의 「🔌 API 변경」을 채운다. 리뷰어도 같은 항목으로 확인한다.

- URL·메서드·상태 코드·오류 코드가 API 규약을 따른다.
- null·비율·날짜 표현이 4번을 따른다.
- 필드 이름·위치를 바꿨다면 `missingReasons`의 키도 함께 바꿨다.
- 기존 필드의 뜻을 바꾸지 않았다.
- `schema.d.ts`를 다시 생성했고, 깨진 사용처를 같은 PR에서 고쳤다.

### 명세 작성 기준

Controller와 DTO에 아래 내용을 반드시 적는다. 빠지면 Swagger에 URL과 필드 이름만 남는다.

| 대상 | 적는 것 | 방법 |
| --- | --- | --- |
| Controller | 도메인 묶음 | `@Tag(name = "etf")` |
| API 메서드 | 한 줄 설명 | `@Operation(summary = ...)` |
| API 메서드 | 성공 상태 코드, 반환할 수 있는 오류 상태와 오류 코드 | `@ApiResponse` — 오류는 `description`에 오류 코드를 적는다. 오류 응답의 `content`는 적지 않는다(아래) |
| 요청 DTO | 검증 조건 | `@NotBlank`, `@Size` 등 검증 어노테이션. springdoc이 필수 여부로 읽는다 |
| 응답 DTO | `null`이 될 수 있는 필드, 단위가 헷갈리는 필드 | `@Schema`에 null 가능 여부와 예시를 적는다 (예: 비율 `0.0045`) |

- 오류 응답(4xx·5xx)의 본문 스키마는 공통 설정(`OpenApiConfig`)이 모두 `application/problem+json` + `ProblemResponse`로 붙인다. 6절의 오류 응답 형식과 같다. `content`를 적지 않으면 springdoc이 정상 반환형을 오류 응답에도 붙이므로, 컨트롤러가 따로 적지 않게 공통 설정에서 맞춘다.

### 명세 확인·타입 생성

- BE는 springdoc-openapi를 쓴다. Spring Boot 4에서는 springdoc-openapi 3.x를 써야 한다. 버전 세대가 맞지 않으면 문서 주소가 404가 된다.
- 서버를 실행한 뒤 `/swagger-ui.html`에서 명세를 확인한다. OpenAPI 문서(JSON)는 `/v3/api-docs`에 있다.
- FE는 `npm run gen:api`로 `/v3/api-docs`에서 타입 파일을 생성해 커밋한다. API 변경이 PR diff에 타입 변경으로 보이고, 영향받는 FE 코드는 `type-check`에서 걸린다. `openapi.yaml`은 따로 커밋하지 않는다.
- FE의 타입 생성 도구와 호출 방법은 [FE](frontend.md) 컨벤션 6번을 따른다.

### 변경

- 필드 추가는 기존 코드를 깨뜨리지 않으므로 필요할 때 바로 한다.
- 필드 이름·타입을 바꾸거나 삭제하면, `type-check`가 알려준 사용처를 같은 PR에서 함께 고친다. 다른 도메인의 코드를 고쳤다면 그 도메인 담당자를 리뷰어로 지정해 승인받는다.
- 경로·메서드를 바꾸거나 삭제할 때도 같다. FE는 호출 주소를 생성된 `paths`로 검사하므로([FE](frontend.md) 컨벤션 6번 `apiPath`), `schema.d.ts`를 다시 생성하면 예전 주소를 쓰는 곳이 `type-check`에서 걸린다. 응답 형태가 그대로여도 마찬가지다.
- FE·BE를 한 저장소에서 함께 배포하므로, 새 필드를 추가하고 옛 필드를 나중에 지우는 병행 변경은 쓰지 않는다.
- 공통 구조(인증, 공통 오류 응답, 페이지네이션)를 바꿀 때는 구현 전에 팀 채널에 공유한다.

## 9. 인증·인가

- 인증이 필요한 API는 `Authorization: Bearer {Access 토큰}` 헤더로 호출한다. 서버는 서명·만료뿐 아니라 회원 존재와 로그인 family 활성 상태를 확인한다. 종료된 family의 Access는 유효기간이 남아 있어도 이후 요청에서 거부한다([인증 설계](../design/auth.md)).
- 인증 API는 `/api/v1/auth` 아래에 둔다. (이메일 회원가입 `POST /api/v1/auth/signup`, 카카오 회원가입 `POST /api/v1/auth/kakao/signup`, 카카오 가입 대기 확인 `GET /api/v1/auth/kakao/signup`, 카카오 로그인 마무리 `POST /api/v1/auth/kakao/login`, 로그인 `POST /api/v1/auth/login`, 재발급 `POST /api/v1/auth/refresh`, 로그아웃 `POST /api/v1/auth/logout`, 카카오 로그인 시작 `/api/v1/auth/oauth2/authorization/kakao`)
- Access 토큰은 응답 본문으로 받아 FE 메모리(Pinia)에만 둔다. localStorage·sessionStorage에 저장하지 않는다.
- Refresh 토큰은 HttpOnly 쿠키로 오가며, FE 코드는 이 쿠키를 읽거나 쓰지 않는다. 같은 출처에서 호출하므로 쿠키는 브라우저가 자동으로 보낸다.
- FE는 `AUTH_TOKEN_EXPIRED`를 받으면 재발급을 한 번만 요청하고, 성공하면 원래 요청을 다시 보낸다. 동시에 받은 요청은 그 재발급 결과를 기다린다. `AUTH_REFRESH_RETRY`를 받으면 재발급을 최대 1회 더 시도하고, 실패하면 추가 반복 없이 재로그인을 안내한다([인증 설계](../design/auth.md)). 그 밖의 401은 7번 인증 오류 코드표에 따라 처리한다. `AUTH_TOKEN_INVALID`와 `AUTH_REFRESH_INVALID`·`AUTH_REFRESH_REUSED`는 인증 상태를 정리하고, `AUTH_LOGIN_FAILED`는 입력 화면에 안내하며, 인증 정보가 없는 `UNAUTHORIZED`는 로그인 안내를 한다. 로그인 API의 401은 재발급 대상으로 처리하지 않는다. (5번의 "4xx는 다시 요청하지 않는다"의 예외)
- 앱을 시작할 때 재발급을 한 번 호출한다. 실패하면 오류로 띄우지 않고 비로그인 상태로 시작한다.
- 로그인한 사용자 본인의 회원 리소스는 `members/me`로 접근한다. `me`는 인증된 본인을 가리키는 경로일 뿐 인증을 자동 적용하지 않는다. 서버는 토큰에서 회원을 식별하고 본인 데이터의 접근을 확인한다. 요청 경로나 본문으로 받은 회원 ID를 인증 근거로 삼지 않는다.
- `members/me` 경로 자체와 모든 하위 경로의 인증 여부를 서버 보안 설정과 구현 테스트로 확인한다. 별도 경로의 회원 전용 메서드도 빠짐없이 인증을 적용하고 비회원 읽기·회원가입 등 공개 API는 명세의 접근권한을 유지한다.
- 역할은 `USER`, `ADMIN`이다. 권한이 없으면 403 `FORBIDDEN`을 반환한다.
- 관리 API는 `/api/v1/admin` 아래에 두고, 보안 설정에서 이 경로 전체를 ADMIN만 허용한다. 지금은 수동 배치 실행·상태 조회(`/api/v1/admin/batch/...`)와 투자성향 테스트 지표 조회(`/api/v1/admin/risk-profile-metrics`)가 있다([데이터 수집 배치](../design/data-pipeline.md) 실행 방식). 토큰이 없으면 401 `UNAUTHORIZED`, USER면 403 `FORBIDDEN`이다. 경로 전체의 접근 제한을 보안 설정 테스트로 확인한다.
- 로그인이 필요한 API는 명세에 `@SecurityRequirement`로 표시한다.
- 로그인 범위는 requirements의 접근권한을 따르며, 세 가지로 나눈다.
  - 인증 필수: `/api/v1/members/me`와 그 하위 경로 전체, 그리고 다른 경로의 회원 전용 API(예: ETF 평가 작성 MVP-D08, 커뮤니티 팔로잉 탭 글 목록 `GET /api/v1/posts/following` MVP-C20). 내 정보·탈퇴·계정 연결·비밀번호 변경·관심 ETF·회원 결과 저장·다시 보기는 `members/me` 아래에 둔다. 평가처럼 ETF 중심 경로에 있는 회원 전용 쓰기 API는 해당 메서드에 별도로 인증을 적용한다. 토큰이 없으면 401. 회원가입 `POST /api/v1/auth/signup` 등 공개 API는 공개 정책을 따른다.
  - 인증 선택: 목록과 AI 추천 카드 API. 비회원은 같은 탭에 테스트 결과가 있으면 유형 세 축·투자 기간·관심 분야를 카드 요청에 전달한다. 서버는 값을 검증하고 위험 한도를 다시 계산해 성향을 반영한다(MVP-L03). 결과가 없으면 ETF 카드 대신 테스트 안내를 표시한다. 회원은 계정에 저장된 테스트 결과와 관심 ETF를 각각 확인해 보유한 추천 요소를 반영한다. 관심 ETF 계산에는 필요한 임베딩이 준비돼야 하며 누락 시 MVP-L04·L09 정책을 따른다. 추천 점수와 화면별 후보 규칙은 MVP-L03~L06을 따른다. 토큰이 없다고 401을 내지 않는다. 토큰이 있는데 만료됐으면 `AUTH_TOKEN_EXPIRED`를 준다.
  - 인증 선택: 회원 페이지 조회 `GET /api/v1/members/{memberId}`. 토큰이 없으면 비회원으로 보고 팔로우 여부를 null로 준다. 토큰이 있는데 만료됐으면 `AUTH_TOKEN_EXPIRED`, 무효면 `AUTH_TOKEN_INVALID`를 준다(MVP-C17·C18). 이 회원의 글 목록 `GET /api/v1/members/{memberId}/posts`는 공개다.
  - 인증 선택: 게시글 상세 `GET /api/v1/posts/{postId}`와 댓글 목록 `GET /api/v1/posts/{postId}/comments`. 토큰이 없으면 비회원으로 보고 `isOwner`를 모두 false로 준다. 토큰이 있는데 만료됐으면 `AUTH_TOKEN_EXPIRED`, 무효면 `AUTH_TOKEN_INVALID`를 준다(MVP-C02·C06). 게시글 목록 `GET /api/v1/posts`는 공개다.
  - 인증 선택: ETF 평가 결과 조회 `GET /api/v1/etfs/{ticker}/rating`. 토큰이 없으면 비회원으로 보고 내 평가(`myRating`)를 null로 준다. 토큰이 있는데 만료됐으면 `AUTH_TOKEN_EXPIRED`, 무효면 `AUTH_TOKEN_INVALID`를 준다(MVP-D09). 내 평가가 섞여 공개 상세 응답과 나눴다. 평가 남기기 `PUT /api/v1/etfs/{ticker}/rating`은 인증 필수다(MVP-D08).
  - 인증 선택: ETF 소식 `GET /api/v1/updates`(화면 전체: 기준 시각, 상단 카드, 내 관심 ETF 소식, 최근 7일 전체 소식. 페이지가 없다)와 소식 상세 `GET /api/v1/updates/{updateId}`. AI 추천 카드 API와 같은 방식이다. 토큰이 없으면 비회원으로 보고 내 관심 ETF 소식을 null로, 관련 ETF 정보를 비회원 기준으로 준다(UPD-05 보충 '관련 ETF 정보'). 토큰이 있는데 만료됐으면 `AUTH_TOKEN_EXPIRED`, 무효면 `AUTH_TOKEN_INVALID`를 준다. 요청 중에 외부 API와 LLM을 부르지 않는다(UPD-01~05, [ADR 0038](../adr/0038-update-explanation-batch-llm.md)). 응답 모양은 API 명세(`UpdatesResponse`, `UpdateDetailResponse`)가 원본이다([Issue #349](https://github.com/Yejin0O0/ssafy-etf/issues/349)). 상단 카드는 소식 상세와 같은 모양이거나 기본 개념 카드 키이고, 전체 소식은 소식 한 건 또는 주 묶음 한 줄의 배열이다. 내 관심 ETF 소식 묶음은 그 ETF의 최근 7일 소식을 모두 담고, 처음 3건과 '+N건 더' 펼치기는 FE가 나눈다. 기준 시각(`asOf`)은 한 번도 성공하지 않은 출처가 있으면 null이다. 관련 ETF 정보(`relatedEtfInfo`)의 비중은 4절 비율 규칙대로 소수다. 화면 문구(출처 문구, 주 묶음 줄, 개념 카드 본문)는 FE가 코드 값으로 고른다.
  - 그 밖(인증 API, 목록 외 ETF 조회·검색·상세, 투자성향 테스트, 공유 화면)은 로그인 없이 쓴다. 테스트 결과 페이지의 유형 기반 후보 `GET /api/v1/etf-recommendations/test-result`도 공개다. 회원·비회원 모두 화면에 보이는 결과 값을 보내고, 서버는 토큰을 읽지 않는다(MVP-T05).
- 화면 주소별 권한과 로그인 뒤 돌아올 곳은 [화면·라우트 대응표](../design/routes.md)를 따른다. 이 절은 API의 인증 범위다.
- 인증 오류 코드는 7번 '인증 오류 코드'를 따른다.
- 토큰 발급·재발급·탈취 감지 방식과 결정 이유는 [인증 및 보안 설계](../design/auth.md) 를 따른다.

## 10. request ID

- 지금은 도입하지 않는다. 동시 요청의 로그를 구분하기 어려워지면 도입한다. ([BE](backend.md) 컨벤션 7번)
- 도입하면 응답 헤더 `X-Request-Id`로 돌려준다. 서비스가 하나라 분산 추적 표준(`traceparent`)은 쓰지 않는다.
- 본문에 담지 않는다. ([ADR 0011](../adr/0011-no-success-response-wrapper.md))
