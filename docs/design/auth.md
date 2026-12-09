# 인증 및 보안 설계

> 원본: 노션 「인증 및 보안 설계」 (2026-12-03 내보내기에서 이전)

>
> ETF 시작 가이드 | AUTH & SECURITY
>

회원 테이블 구조는 [ERD와 테이블 정의](erd.md) 의 '1. 인증', 회원 기능 규칙은 [requirements/auth.md](../requirements/auth.md)(MVP-A01~A10)를 따릅니다.
FE·BE 공통 규칙은 [API 규약](../conventions/api.md) 의 '9. 인증·인가'와 '7. 오류 코드'를 따릅니다.
이 문서는 BE 내부 설계와 그 근거를 다룹니다.

## 01. 회원·로그인 방식

| 항목 | 결정 |
| --- | --- |
| 로그인 수단 | 카카오 로그인(메인) + 이메일 회원가입(보조). 가입은 열어 두고, 평가자 계정은 테스트하면서 미리 만들어 둔다 |
| 소셜 제공자 | 카카오. 네이버·구글은 나중에 `provider` 값만 추가 |
| 회원 정보 | 이메일 회원: 이메일·비밀번호·닉네임. 카카오 회원: 카카오 회원번호·닉네임(가입 때 직접 입력). 카카오 이메일·닉네임은 받지 않는다(MVP-A01) |
| 카카오 동의 항목 | 카카오에서는 회원번호만 받는다. 첫 로그인 때 서비스의 닉네임 입력·동의 화면을 거쳐 가입한다 |
| 서비스 필수 동의 | 이용약관, 개인정보 수집·이용, 만 14세 이상. 전화번호·프로필 사진·마케팅 동의는 받지 않음 (MVP-A01). 동의한 약관 버전과 시각을 회원에 저장한다(이용약관·개인정보 한 묶음 버전, [ERD](erd.md) `member`). 버전은 서버가 정하고(BE `Terms.CURRENT_VERSION`) 가입 요청은 세 동의를 true로만 보낸다 |
| 닉네임 | 2~10자 한글·영문·숫자, 영문 대소문자 무시 중복 불가, 입력 중 사용 가능 여부 표시 (MVP-A01) |
| 계정 연결 | 같은 이메일이어도 자동으로 합치지 않음. 로그인 수단별 테이블을 나눠 두고 추후 계정 연결 기능으로 붙임 |
| 역할 | `USER`, `ADMIN`. ADMIN은 수동 배치 실행·상태 조회(`/api/v1/admin/**`)에만 쓴다. 가입은 모두 USER로 하고, ADMIN은 화면에서 만들지 않고 담당자 계정의 역할을 DB에서 바꾼다([로컬 DB 구축](../conventions/local-db.md) 7절). 비회원은 로그인하지 않은 상태라 역할이 없음 |
| 비밀번호 | BCrypt 해시 저장. 8~64자, 영문·숫자 필수, 특수문자 선택, 이메일과 같으면 거절 (MVP-A01) |
| 로그인 실패 | 같은 이메일로 5회 연속 실패 시 10분 잠금, 비밀번호 재설정 시 해제 (MVP-A02) |
| 이메일 정규화 | 앞뒤 공백 제거, 영문 소문자 변환. 가입·중복 확인·로그인·로그인 잠금·비밀번호 찾기에 같은 값을 쓴다. `+` 별칭과 점(.)은 바꾸지 않는다 (MVP-A01) |
| 이메일 인증 | 6자리 코드, 10분 유효, 재발송 1분 간격, 5회 틀리면 무효. 재발송하면 이전 코드는 즉시 무효이고 최근 코드만 유효, 틀린 횟수는 코드마다 새로 센다. 틀리면 400 `AUTH_VERIFICATION_CODE_MISMATCH`와 남은 횟수(`remainingAttempts`), 바로 전 코드·이미 확인한 코드는 410 `AUTH_VERIFICATION_CODE_EXPIRED`다(확인한 코드로 증표를 다시 주지 않는다). 1분 안에 다시 보내면 429 `TOO_MANY_REQUESTS`와 남은 초(본문 `retryAfterSeconds`, `Retry-After` 헤더). 메일 발송이 실패하면 502 `EXTERNAL_SERVICE_ERROR`이고 새 코드 기록을 남기지 않아 바로 다시 보낼 수 있다 (MVP-A01) |
| 이메일 인증 증표 | 코드가 맞으면 가입용 증표를 준다. 30분 유효·1회용이고 인증한 이메일에 묶인다. 가입 요청은 이메일을 따로 받지 않고 증표의 이메일로 가입한다. 가입이 성공한 트랜잭션에서 사용 처리하고, 가입이 실패하면(닉네임 중복 등) 30분 안에 같은 증표로 다시 시도할 수 있다. 코드를 새로 보내면 이전 증표도 무효다. 만료·사용됨·무효는 이유를 구분하지 않고 `AUTH_VERIFICATION_PROOF_EXPIRED`(410)와 '이메일 인증을 다시 해 주세요'로 답한다 (MVP-A01) |
| 비밀번호 찾기 | 메일 링크, 30분 유효·1회용, 새로 요청하면 이전 링크 무효. 사용됨·만료·무효 링크는 이유를 구분하지 않고 같은 응답과 '링크가 만료됐어요. 다시 요청해 주세요'를 보여준다. 재설정하면 그 계정의 모든 로그인 family를 종료해 기존 Access·Refresh를 거부함 (MVP-A04) |
| 메일 발송 | 이메일 인증·비밀번호 찾기에 필요. 팀 Gmail 계정의 SMTP(앱 비밀번호)로 보낸다(`spring-boot-starter-mail`). 로컬을 포함한 모든 실행 환경에서 실제로 발송하며, 앱 비밀번호는 환경 변수로 넣고 Git에 올리지 않는다. 앱 로그에는 받는 사람(가린 값)·메일 종류·성공 여부만 남기고 인증 코드·재설정 링크·본문은 남기지 않는다([BE 규약](../conventions/backend.md) 7절). 발송부는 `MailSender` 같은 인터페이스 뒤에 두고, 자동 테스트에서는 가짜 발송부로 바꿔 보낸 내용을 확인한다(실제 발송 안 함). 하루 약 500통 제한은 시연 규모에 충분하다. 화면에 '메일이 안 보이면 스팸함을 확인해 주세요'를 안내한다 |
| 보안 프레임워크 | Spring Security + OAuth2 Client |
| 탈퇴 | 완전 삭제. 회원·로그인 수단·관심 ETF·투자 성향 결과·Refresh 토큰을 모두 삭제하고, 카카오 회원은 카카오 연결 끊기(unlink)를 호출(실패해도 우리 쪽 삭제는 완료). 테스트 응답 로그는 사용자 ID만 지워 익명으로 남기고(MVP-T10), 평가는 집계에서 제외(MVP-D08), 커뮤니티 게시글·댓글은 작성자 연결만 끊어 '탈퇴한 회원'으로 남긴다(MVP-C02·C06) (MVP-A06) |
| 비로그인 접근 범위 | 인증 필수·선택·공개 API는 [API 규약](../conventions/api.md) 9절의 접근권한을 따른다 |

## 02. 토큰

| 항목 | 결정 |
| --- | --- |
| Access 토큰 | 응답 본문으로 전달, FE 메모리(Pinia)에 보관, 만료 30분 |
| Refresh 토큰 | HttpOnly 세션 쿠키(Max-Age 없음). 토큰별 `expires_at`은 발급 시각 + 7일이며 재발급 시 새로 7일을 부여한다. 마지막 사용자 행동 기준의 별도 비활성 시간은 두지 않는다(MVP-A02·A10). 브라우저 종료 시 보통 세션 쿠키가 제거되지만 세션 복원으로 남을 수 있다 |
| 쿠키 속성 | `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`. `Secure`는 로컬·시연에서도 그대로 둔다. Chrome·Edge·Firefox는 `http://localhost`를 보안 출처로 보아 `Secure` 쿠키를 저장하므로 프로필별 예외를 두지 않는다. 시연 브라우저는 Chrome으로 고정한다(Safari는 localhost에서 저장하지 않을 수 있다) |
| 서명 | HS256. 비밀키는 환경변수로 관리 (06 '비밀 값 관리' 참고) |
| Access에 담는 값 | `sub`(회원 ID), `role`, 로그인 family를 식별할 서버 발급 식별자. 이메일·닉네임 같은 개인정보는 넣지 않음 |
| 서버 저장 | DB `refresh_token` 테이블(구조는 [ERD](erd.md) 참고). 토큰 원문 대신 해시 저장 |
| 로그인 종료 후 Access | 인증 요청마다 회원 존재와 해당 family 활성 상태를 서버에서 확인한다. 종료된 family나 삭제된 회원의 Access는 만료 전이라도 이후 요청에서 거부한다 |

### Access 즉시 무효화 확인

- 로그인마다 독립적인 서버 측 family 상태를 만들고 Access에 서버가 발급한 family 식별자를 담는다. 인증이 필요한 요청은 JWT의 서명·만료를 검증한 뒤 회원이 존재하고 토큰의 family가 해당 회원에게 속하며 활성 상태인지 서버에서 확인한다. 일치하지 않거나 상태를 확인할 수 없으면 인증을 허용하지 않는다.
- 일반 로그아웃과 Refresh 재사용 감지는 해당 family만 종료한다. 비밀번호 재설정은 회원의 모든 family를 종료하며 회원 탈퇴 시에는 회원과 연관 family를 삭제한다. 종료·삭제 완료 후 새로 들어온 요청부터 이전 Access와 Refresh를 거부한다. 이미 인증을 통과해 처리 중인 요청의 취소까지 보장하지 않는다.
- family 활성 상태는 회전 중 사용된 개별 Refresh 행과 분리해 관리한다. 정상 재발급으로 이전 Refresh를 사용 처리해도 family는 활성으로 유지한다. 종료 상태는 기발급 Access의 유효기간 동안 판정할 수 있어야 하며 서버 측 상태를 확인할 수 없을 때 토큰을 통과시키지 않는다. 상태 저장 및 조회 방법은 [ERD](erd.md)를 따른다.
- 매 인증 요청에 서버 상태 조회가 필요하므로 기존 서명만 검사하던 방식보다 DB 조회가 늘어난다. 캐시를 추가한다면 폐기 직후의 거부를 보장하도록 무효화 방식을 먼저 정한다.

## 03. Refresh Rotation

- 재발급할 때마다 새 Refresh를 발급한다. 이전 토큰은 삭제하지 않고 `used_at`에 사용 시각만 기록한다
- `family_id`: 로그인 한 번에서 이어지는 토큰 묶음(R1 → R2 → R3 …). 로그인할 때마다 새로 만든다
- 이미 사용한 토큰이 사용 시각으로부터 10초 미만에 다시 오면 즉시 family를 폐기하지 않고 `AUTH_REFRESH_RETRY`를 반환한다. 이 요청에 새 Access·Refresh 토큰을 발급하지 않는다. 유예 중 재사용을 정상 요청으로 확정하지 않는다.
- FE는 `AUTH_REFRESH_RETRY`를 받으면 재발급을 최대 1회 더 시도한다. 브라우저가 그사이 새 쿠키를 받았다면 성공할 수 있지만, 첫 응답 유실 등으로 재시도도 실패하면 추가 반복 없이 다시 로그인하도록 안내한다.
- 사용 후 10초 이상 지난 토큰의 재사용은 탈취 가능성으로 보고 해당 family를 종료해 해당 Refresh·Access를 이후 요청부터 거부하고 `AUTH_REFRESH_REUSED`를 반환한다. 다른 로그인 family는 유지한다.
- 없는 토큰·만료된 토큰은 `AUTH_REFRESH_INVALID`
- 만료 행 정리: @Scheduled로 하루 한 번 `expires_at`이 지난 `refresh_token` 행을 삭제(사용한 행 포함)
- 같은 정리 작업에서 `login_session`도 지운다. 종료된 family는 `revoked_at`부터 30분(기발급 Access 유효기간)이 지나면 그 family의 `refresh_token` 행과 함께 지운다. 활성 family는 남은 `refresh_token` 행이 없으면 지운다(마지막 Refresh가 만료됐으면 그 family의 Access도 이미 만료됐다). 지운 family의 옛 Refresh가 다시 오면 `AUTH_REFRESH_INVALID`로 거부한다

## 04. 흐름

### 이메일 로그인

1. `POST /api/v1/auth/login` → Access(본문) + Refresh(쿠키) 발급, 새 family 생성, Refresh 해시를 DB에 저장
2. 이메일·비밀번호가 틀리면 `AUTH_LOGIN_FAILED`. 어느 쪽이 틀렸는지, 가입 여부는 드러내지 않음('이메일 또는 비밀번호가 맞지 않아요', MVP-A02). 잠금 상태는 `AUTH_LOGIN_LOCKED`(429)

### 카카오 로그인

1. FE가 돌아갈 곳(`returnTo`, MVP-A03)을 sessionStorage에 보관하고 `/api/v1/auth/oauth2/authorization/kakao`로 이동한다. BE는 돌아갈 곳을 받지도 들고 다니지도 않는다
2. 카카오 로그인 (회원번호만 받음)
3. 카카오가 `/api/v1/auth/login/oauth2/code/kakao`로 돌아옴 → 백엔드가 카카오 회원번호로 `social_account`를 조회한다. 없으면 닉네임 입력·필수 동의 화면을 거친 뒤 `member`와 `social_account`를 만든다(MVP-A01). 그 화면까지 카카오 회원번호는 시도별 이름을 가진 서명한 가입용 쿠키에 담아 둔다(HttpOnly, 10분, `Secure; SameSite=Strict; Path=/api/v1/auth`, 내용은 회원번호·가입 시도 번호와 용도 `signup`, JWT 서명 키로 서명). 가입 요청 `POST /api/v1/auth/kakao/signup`은 이 쿠키의 회원번호만 쓰고, FE가 보낸 회원번호는 받지 않는다. 가입이 끝나면 쿠키를 지운다. FE는 HttpOnly 쿠키를 읽을 수 없으므로 동의 화면 주소의 시도 번호를 `GET /api/v1/auth/kakao/signup?attemptId=…`으로 보내 쿠키와 일치하는지 확인한다(200이면 가입 가능, `signupAttemptId`를 준다). 가입 요청은 이 번호를 함께 보낸다. 각 시도는 자신의 쿠키만 읽고 가입 성공 시 그 쿠키만 지운다. 해당 시도의 쿠키가 없거나 위조·만료·번호 불일치면 410 `AUTH_KAKAO_SIGNUP_EXPIRED`이고 FE는 로그인 화면으로 보낸다
4. 기존 회원이면 콜백마다 새 시도 번호를 만들고 이 번호를 주소에 담아 FE로 보낸다. 시도별 이름을 가진 서명한 로그인용 쿠키(HttpOnly, 1분, `Secure; SameSite=Strict; Path=/api/v1/auth`)를 주고 FE의 `/auth/callback`으로 리다이렉트한다. 콜백에서는 Refresh를 주지 않는다. 콜백은 화면 이동이라 FE의 세션 잠금 밖이고, 진행 중인 재발급 응답이 새 Refresh 쿠키를 덮을 수 있기 때문이다(MVP-A02)
5. FE가 콜백 주소의 시도 번호를 담아 세션 잠금 안에서 `POST /api/v1/auth/kakao/login`을 호출해 Access와 Refresh 쿠키를 받는다. 로그인용 쿠키의 시도 번호가 다르면 토큰을 주지 않는다. 성공 시 해당 시도의 로그인용 쿠키만 지우고, 쿠키가 없거나 만료됐거나 시도가 다르면 401 `AUTH_OAUTH_FAILED`다. sessionStorage에 비회원 테스트 결과의 resultId가 있으면 저장 여부를 묻고 [저장] 선택 시 계정으로 옮긴다(claim, MVP-T12. [시스템 아키텍처](architecture.md) 의 '② 사용자 흐름' 참고)
6. 사용자가 카카오 인증 화면에서 취소하면(카카오가 `error=access_denied`로 돌려보냄) 오류 코드 없이 FE 로그인 화면으로 리다이렉트한다. 그 밖의 실패는 FE 로그인 화면으로 리다이렉트하면서 오류 코드(`AUTH_OAUTH_FAILED`)를 쿼리로 전달한다. 어느 쪽이든 로그인 화면은 sessionStorage의 돌아갈 곳을 유지하고, 로그인 화면을 닫으면 그곳으로 돌아간다(MVP-A03)

- 카카오 로그인과 가입은 탭 간 인증 응답 경합을 막기 위해 Web Locks를 지원하는 브라우저에서만 진행한다. 지원하지 않으면 인증을 시작하거나 마무리하지 않고 최신 Chrome 또는 Edge를 안내한다.
- Spring Security 기본 경로(`/oauth2/authorization/*`, `/login/oauth2/code/*`)를 `/api/v1/auth` 아래로 바꿔, Vite 프록시와 Nginx의 `/api` 규칙을 그대로 쓴다
- 카카오가 주는 액세스 토큰은 회원 확인에만 쓰고 저장하지 않는다. 탈퇴 시 연결 끊기는 어드민 키와 카카오 회원번호로 호출
- OAuth 진행 중 `state` 값은 쿠키 기반 저장소(`AuthorizationRequestRepository` 구현)에 잠깐 보관한다(서명한 값, 10분). Spring Security를 세션 없이(STATELESS) 설정하므로 기본 세션 저장소는 쓰지 않는다. 카카오에서 돌아오는 요청은 다른 사이트에서 오는 이동이라, 이 쿠키는 `SameSite=Lax`여야 전달된다(Refresh 쿠키의 Strict와 별개)
- 카카오 리다이렉트 주소는 브라우저가 보는 FE 주소로 두 개를 등록한다. 로컬 개발(Vite)은 `http://localhost:5173/api/v1/auth/login/oauth2/code/kakao`(기본값), 노트북 시연은 `http://localhost/api/v1/auth/login/oauth2/code/kakao`다. BE는 `KAKAO_REDIRECT_URI`로 받은 값을 그대로 쓴다. 서버로 옮기면 서버 주소를 추가한다([서버 이전 체크리스트](server-migration.md)).
- 키는 `KAKAO_CLIENT_ID`(REST API 키)로 넣는다. 카카오 앱에서 클라이언트 시크릿 사용을 켰으면 `KAKAO_CLIENT_SECRET`도 넣는다. 키를 비워도 서버는 뜨지만 카카오 로그인은 되지 않는다.
- 카카오 연결 끊기 알림(MVP-A06)은 카카오 서버가 우리 서버로 보내는 요청이라 노트북 시연에서는 오지 않는다. 처리 로직은 카카오 형식의 요청을 직접 보내는 통합 테스트로 확인하고, 실제 수신은 서버로 옮길 때 확인한다. 시연에서 탈퇴는 서비스 안의 회원 탈퇴로 보여준다.

### 카카오 연결 끊기 알림

사용자가 카카오 쪽 설정에서 우리 앱과의 연결을 끊으면 카카오가 `/api/v1/auth/kakao/unlink-callback`으로 알림을 보낸다. 회원 탈퇴와 같이 처리한다(MVP-A06).

1. 카카오가 보낸 요청인지 먼저 확인한다. 카카오가 정한 인증 헤더를 앱의 키와 비교하고, 형식은 구현할 때 카카오 문서로 확인한다. 맞지 않으면 401로 답하고 아무것도 지우지 않는다
2. 회원번호로 카카오 계정을 찾아 회원 탈퇴와 같은 삭제를 한다. 카카오에 연결 끊기를 다시 요청하지 않는다
3. 없는 회원번호여도 200으로 답한다. 같은 알림이 두 번 오거나, 우리 쪽 탈퇴로 먼저 지워진 뒤 알림이 와도 추가 삭제나 외부 호출 없이 끝난다
4. 노트북 시연에서는 알림이 오지 않으므로 카카오 형식의 요청을 직접 보내는 통합 테스트로 확인한다(위 카카오 로그인 마지막 항목)

### 공통

1. API 요청: `Authorization: Bearer {Access}`
2. `AUTH_TOKEN_EXPIRED`(401): `/api/v1/auth/refresh`로 새 Access·Refresh를 받고 원래 요청 재시도. axios 인터셉터는 재발급 요청을 하나만 보내고, 나머지 요청은 그 결과를 기다렸다가 재시도
3. 새로고침: 앱 시작 시 `/api/v1/auth/refresh` 한 번 호출. 실패(쿠키 없음 등)는 오류가 아니라 비로그인 상태로 시작한다는 뜻이다. FE는 조용히 처리한다
4. 로그아웃: 해당 family를 서버에서 종료하고 Refresh 쿠키를 만료한다. 이후 동일 family의 Access·Refresh 인증 요청을 거부한다. 비밀번호 재설정은 해당 회원의 모든 family를 종료하며, 탈퇴는 회원·연결된 family를 삭제해 기존 토큰을 거부한다.

## 05. 인증 오류 코드

[API 규약](../conventions/api.md)  6번의 Problem Details 형식을 따른다. 코드 목록의 기준은 [API 규약](../conventions/api.md)  7번이며, 아래 표는 인증 관련 코드를 모아 둔 것이다.

| `code` | 상태 | 상황 | FE 처리 |
| --- | --- | --- | --- |
| `UNAUTHORIZED` | 401 | 로그인이 필요한 API를 토큰 없이 호출 | 로그인 화면 안내 |
| `AUTH_TOKEN_EXPIRED` | 401 | Access 만료 | 재발급 후 재시도 |
| `AUTH_TOKEN_INVALID` | 401 | 서명·형식이 올바르지 않거나 회원·로그인 family가 유효하지 않은 Access | 로그아웃 |
| `AUTH_REFRESH_INVALID` | 401 | Refresh가 없거나 만료됐거나, 종료된 family의 Refresh | 로그아웃 (앱 시작 시에는 비로그인 상태로 시작) |
| `AUTH_REFRESH_RETRY` | 401 | 유예 시간 안의 재사용(동시 요청) | 한 번 더 재발급 시도 |
| `AUTH_REFRESH_REUSED` | 401 | 이미 사용한 토큰 재사용(탈취 의심) | 로그아웃 + 다시 로그인 안내 |
| `AUTH_LOGIN_FAILED` | 401 | 이메일 또는 비밀번호 불일치 | 입력 화면에 안내 |
| `AUTH_LOGIN_LOCKED` | 429 | 같은 이메일로 5번 연속 실패, 10분 잠금 | 입력 화면에 안내 |
| `MEMBER_EMAIL_DUPLICATED` | 409 | 이메일 회원가입 시 이미 가입된 이메일 | 입력 화면에 안내 |
| `MEMBER_NICKNAME_DUPLICATED` | 409 | 이미 쓰는 닉네임 | 입력 화면에 안내 |
| `AUTH_VERIFICATION_CODE_MISMATCH` | 400 | 이메일 인증 코드가 틀림. 본문 `remainingAttempts`에 남은 횟수 | 입력 화면에 남은 횟수 안내 |
| `AUTH_VERIFICATION_CODE_EXPIRED` | 410 | 이메일 인증 코드 만료·5번 틀림·새 코드로 바뀜·이미 확인함 | '코드를 다시 받아 주세요' 안내 |
| `AUTH_VERIFICATION_PROOF_EXPIRED` | 410 | 가입에 낸 인증 증표가 없거나 만료·사용됨·무효 | '이메일 인증을 다시 해 주세요' 안내 |
| `TOO_MANY_REQUESTS` | 429 | 인증 코드·재설정 메일을 1분 안에 다시 요청. 본문 `retryAfterSeconds`에 남은 초 | 남은 시간 안내 |
| `FORBIDDEN` | 403 | 권한 부족 | 안내 |
| `AUTH_KAKAO_SIGNUP_EXPIRED` | 410 | 카카오 가입용 쿠키가 없거나 만료됨 | 로그인 화면으로 보내 카카오 로그인부터 다시 |
| `AUTH_OAUTH_FAILED` | 401 | 카카오 로그인 실패(사용자가 취소한 경우는 코드 없이 리다이렉트). 콜백 실패는 리다이렉트 쿼리로, 로그인 마무리 요청의 실패는 응답 본문으로 알린다 | 로그인 화면에 안내 |

- Spring Security 필터 단계에서 나는 오류도 같은 형식으로 응답하도록 `AuthenticationEntryPoint`와 `AccessDeniedHandler`를 구현한다

## 06. 보안 운영

### 시연 서버 접근 제한

- KRX·KG제로인은 일반 공개를 허용하지 않고, 팀원·평가자 등 지정된 인원에게만 시연하는 것을 허용했다([데이터 정리본 v0.1](../data/sources.md) 의 '이용 범위')
- 노트북 시연은 외부에 노출되지 않으므로 따로 접근 제한을 두지 않는다. 서버로 옮길 때의 접근 제한 방식은 [서버 이전 체크리스트](server-migration.md)에서 정한다.

### 비밀 값 관리

- 관리 대상: KRX 인증키, 카카오 REST API 키·어드민 키, JWT 서명 비밀키, Gmail 앱 비밀번호
- 로컬 개발 시 비밀 값은 `backend/.env`에 보관해 환경변수로 읽는다. `.env`는 Git에서 제외하며 실제 값을 코드나 저장소에 올리지 않는다.
- 배포 환경에서는 환경변수 또는 해당 환경의 시크릿 관리 기능으로 주입한다. 로컬·운영 설정을 분리하고 필요한 설정값만 실행 환경에서 읽는다.

### 데이터 이용 범위

- 화면에 출처 문구('한국거래소 통계정보', '제로인(ETFro)')를 표시한다
- 원 데이터와 서비스 산출값(위험 수준 등)을 구분해 표시한다
- 세부 조건은 [데이터 정리본 v0.1](../data/sources.md) 의 '이용 범위', '출처별 검증 결과와 이용 조건'을 따른다

### 브라우저 보안 설정 요약

| 항목 | 결정 |
| --- | --- |
| CSRF | Refresh 쿠키는 재발급·로그아웃에만 쓰이고 `SameSite=Strict`라 별도 토큰 없음 |
| CORS | 로컬은 Vite 프록시, 배포는 Nginx로 같은 출처에서 동작하므로 설정하지 않음 |
| OAuth `state` 쿠키 | `SameSite=Lax` (카카오에서 돌아오는 요청에 전달되어야 함) |
| 카카오 가입용 쿠키 | HttpOnly, 10분, 서명. 카카오 회원번호를 닉네임·동의 화면까지 들고 있음 |
| 카카오 로그인용 쿠키 | HttpOnly, 1분, 서명. 콜백에서 로그인 마무리 요청까지 카카오 회원번호를 들고 있음 |
| 토큰 보관 | Access는 메모리, Refresh는 HttpOnly 쿠키. localStorage에 토큰을 두지 않음 |

## 07. Redis 전환 대비

- 저장 방식은 `RefreshTokenStore` 인터페이스 뒤에 둔다. 지금은 MyBatis 구현체만 만들고, 나중에 Redis 구현체로 교체
- 인터페이스는 토큰 저장, 사용 표시, family 종료(`revoked_at` 기록), 회원의 모든 family 종료, 탈퇴 시 삭제를 포함한다. Redis로 바꿀 때는 TTL이 만료 행 정리를 대신하므로 `refresh_token` 테이블과 그 정리만 없어지고, 로그인·재발급 서비스 코드는 그대로
- 로그인 family 상태(`login_session`)는 인증 요청마다 확인하는 값이라 Redis로 옮기지 않고 MySQL에 둔다
- 캐시가 필요하면 `@Cacheable`(Spring Cache)로 작성. 지금은 메모리 캐시, 나중에 설정만 Redis로 변경

## 08. 남은 확인·결정

- [x]  비로그인 접근 범위 → [API 규약](../conventions/api.md) 9절
- [x]  시연·서버 접근 제한: 노트북 시연은 두지 않음, 서버 이전 때 [서버 이전 체크리스트](server-migration.md) (06)
- [x]  비밀 값 관리: 로컬 `.env`, 배포 환경변수 또는 시크릿 관리 기능 (06)
- [ ]  확정한 Refresh 10초 유예·재시도 흐름을 동시 요청, 여러 탭, 첫 응답 유실 사례로 구현 검증
- [ ]  구현 시 Chrome에서 `http://localhost` 로그인 → 재발급 → 로그아웃으로 `Secure` 쿠키 동작 확인
- [x]  카카오 디벨로퍼스 앱 등록, 동의 항목(없음)·리다이렉트 주소 설정
