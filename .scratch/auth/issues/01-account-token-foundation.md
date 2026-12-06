---
요구사항 ID: "MVP-A01, MVP-A02"
대분류: "회원"
중분류: "계정"
소분류: "계정·토큰"
기능: "회원 계정과 로그인 토큰"
기능 설명: "이메일 계정과 카카오 계정을 저장하고, 로그인 상태를 JWT(Access 토큰 + Refresh 토큰)로 유지하며, 현재 회원을 알려준다."
제한사항: "한 회원은 이메일 계정과 카카오 계정 중 하나만 가지며 둘을 연결하지 않는다. 이메일은 대소문자를 구분하지 않고 앞뒤 공백을 지워 비교한다. 비밀번호는 단방향 해시로만 저장한다. 닉네임은 2~10자, 한글·영문·숫자만(공백·특수문자 불가)이며 영문 대소문자를 구분하지 않고 회원끼리 겹칠 수 없다. Refresh 토큰 쿠키는 만료 시각이 없는 세션 쿠키라 브라우저를 닫으면 로그인이 끝난다. 서버 쪽 비활성 만료는 없다. 계정별로 모든 Refresh 토큰을 지울 수 있어야 한다. 비회원은 GET /api/v1/members/me에 401."
접근권한: "전체 사용자"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 회원 계정과 로그인 토큰

인증 방식은 [ADR 0009](../../../docs/adr/0009-jwt-refresh-token-rotation.md)와 [인증 설계](../../../docs/design/auth.md)를 따른다.

## 무엇을 만드는가
- 계정 저장소: `member`, `local_account`, `social_account`, `login_session`, `refresh_token` 테이블([ERD](../../../docs/design/erd.md)). 닉네임, 이메일 계정의 정규화된 이메일과 비밀번호 해시, 카카오 계정의 카카오 회원번호, 동의한 약관 버전과 시각, 가입 시각을 저장한다.
- 이메일 정규화: 앞뒤 공백 제거, 소문자 변환. 정규화된 이메일, 카카오 회원번호, 소문자로 맞춘 닉네임은 각각 유일하다.
- 로그인 토큰 발급: 로그인하면 Access 토큰(본문, 30분)과 Refresh 토큰(HttpOnly 세션 쿠키, 만료 시각 없음)을 내려준다. Refresh는 DB에 해시로 저장하고 재발급마다 바꾼다(Rotation).
- `POST /api/v1/auth/refresh`: Refresh 쿠키로 새 Access·Refresh를 발급한다. 오류 코드는 API 규약의 인증 오류 코드를 따른다.
- 계정별 로그인 종료: 비밀번호 재설정(09)은 그 계정의 모든 로그인 family를 종료(`revoked_at`)하고, 회원 탈퇴(11)는 family와 Refresh 토큰을 지울 수 있게 한다. 하루 한 번 정리 작업은 [인증 설계](../../../docs/design/auth.md) 03절을 따른다.
- `GET /api/v1/members/me`: 현재 회원의 닉네임, 로그인 방식과(이메일 계정이면) 이메일.
- `GET /api/v1/auth/nicknames/availability?nickname=`: 닉네임 사용 가능 여부. 규칙 위반이면 그 이유를 함께 준다. 가입(03, 05)이 같은 규칙과 중복 확인을 쓴다.
- 회원 전용 API들(관심 ETF 01·02 등)은 `Authorization: Bearer {Access 토큰}`으로 현재 회원을 판별한다.

이메일 계정과 카카오 계정을 연결하지 않는 이유는 ADR 0003에 있다.

## 수용 기준
- [ ] `User@Example.com `과 `user@example.com`이 같은 이메일로 취급된다.
- [ ] 같은 이메일의 이메일 계정, 같은 회원번호의 카카오 계정은 하나만 만들어진다.
- [ ] 비밀번호 원문이 어디에도 저장·기록되지 않는다.
- [ ] Refresh 쿠키에 Expires/Max-Age가 없고 HttpOnly, Secure, SameSite=Strict다.
- [ ] 계정의 모든 family를 종료한 뒤 그 계정의 기존 Refresh 쿠키로 재발급하면 `AUTH_REFRESH_INVALID`이고, 기존 Access로 인증 요청을 하면 `AUTH_TOKEN_INVALID`다.
- [ ] 로그인 상태에서 `GET /api/v1/members/me`가 닉네임과 로그인 방식을 돌려준다. 토큰 없이 부르면 401 `UNAUTHORIZED`다.
- [ ] 1자·11자·공백·특수문자 닉네임은 쓸 수 없고, `Etf`가 있으면 `etf`도 쓸 수 없다.

## Comments


- 2026-12-06: 2차 문서 검토 N11. Refresh 삭제 대신 family 종료(`revoked_at`)로 맞추고 `login_session`을 더했다.
