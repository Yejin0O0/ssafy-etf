---
요구사항 ID: "MVP-C18, MVP-A06"
대분류: "커뮤니티"
중분류: "팔로우"
소분류: "팔로우·언팔로우"
기능: "팔로우 테이블과 팔로우·언팔로우 API"
기능 설명: "회원이 다른 회원을 팔로우하거나 언팔로우하고, 그 결과 상태와 상대의 팔로워 수를 돌려받는다."
제한사항: "MVP-C18을 따른다. 회원만, 자기 자신은 FOLLOW_SELF_NOT_ALLOWED. 없거나 탈퇴한 대상은 MEMBER_NOT_FOUND. 같은 요청을 반복해도 결과가 같다. 수 제한 없음. 탈퇴하면 관계를 함께 지운다."
접근권한: "회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: ["#32"]
---

# 팔로우 테이블과 팔로우·언팔로우 API

## 무엇을 만드는가

- **마이그레이션**: `follow` 테이블([ERD](../../../docs/design/erd.md)). PK(`follower_id`, `followee_id`), 인덱스(`followee_id`, `created_at`), 두 FK 모두 `ON DELETE CASCADE`. 자기 자신 행을 DB에서도 막을지(`CHECK`)는 구현 때 정하되 서버 검증은 필수다.
- **API** (`member` 도메인, 회원 전용)
  - `PUT /api/v1/members/{memberId}/follow`: 팔로우. 이미 팔로우 중이면 그대로 성공. `INSERT IGNORE`처럼 PK로 중복을 막는다.
  - `DELETE /api/v1/members/{memberId}/follow`: 언팔로우. 팔로우하지 않았거나 대상이 탈퇴했어도 성공.
  - 둘 다 `200`과 `{ "following": boolean, "followerCount": number }`(대상 회원의 팔로워 수)를 돌려준다. 화면이 이 값으로 버튼과 수를 맞추기 때문에, DELETE도 `204` 대신 본문 있는 `200`을 쓴다.
- **오류**
  - 자기 자신: 400 `FOLLOW_SELF_NOT_ALLOWED`.
  - 팔로우 대상이 없거나 탈퇴함: 404 `MEMBER_NOT_FOUND`. 대상 확인 뒤 저장 사이에 대상이 탈퇴해 FK 위반이 나도 같은 404로 바꾼다.
  - 비로그인: 401(인증 공통).
- springdoc 명세에 응답과 오류 코드를 적는다([ADR 0010](../../../docs/adr/0010-code-first-api-spec.md)).

## 수용 기준

- [ ] 회원 A가 B를 팔로우하면 `following: true`, B의 `followerCount`가 1 늘어난 값을 받는다.
- [ ] 같은 팔로우를 두 번 보내도 행은 1개이고 두 번째도 200이다. 동시에 보내도 행은 1개다.
- [ ] 팔로우하지 않은 상태에서 언팔로우해도 200, `following: false`.
- [ ] A가 A를 팔로우하면 400 `FOLLOW_SELF_NOT_ALLOWED`이고 행이 생기지 않는다.
- [ ] 없는 회원 ID를 팔로우하면 404 `MEMBER_NOT_FOUND`.
- [ ] 비로그인 요청은 401이다.
- [ ] B가 탈퇴하면 A→B, B→A 행이 모두 사라지고 A의 팔로잉·팔로워 수가 줄어든다.
- [ ] 탈퇴한 B를 언팔로우하면 200이다.
- [ ] 대상 확인 뒤 저장 전에 대상이 지워지면(FK 위반) 500이 아니라 404 `MEMBER_NOT_FOUND`다.

## Comments

- 2026-12-08: 수 제한이 없어서 관심 ETF처럼 `member` 행을 잠그지 않는다.
- 2026-12-08: 탈퇴 처리(auth/11)는 FK CASCADE로 자동 반영된다. 탈퇴 코드에 따로 지우는 쿼리를 넣지 않는다.
