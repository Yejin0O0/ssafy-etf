---
요구사항 ID: "MVP-A01, MVP-A02, MVP-A04"
대분류: "회원"
중분류: "인증 보조"
소분류: "정리 작업"
기능: "인증 정리 작업을 배치 설정으로 켜고 끄기"
기능 설명: "만료된 Refresh 토큰·로그인 실패 기록·이메일 인증 기록·비밀번호 재설정 링크를 지우는 정리 작업이 `etf.batch.enabled` 설정을 따르게 한다."
제한사항: "BE 컨벤션 9절대로 `@ConditionalOnProperty(name = \"etf.batch.enabled\", havingValue = \"true\", matchIfMissing = true)`로 등록한다. 프로필 이름으로 동작을 바꾸지 않는다. 정리 규칙(무엇을 언제 지우는지)은 바꾸지 않는다."
접근권한: "시스템"
기획범위: "MVP"
_status: needs-triage
_blocked_by: []
---

# 인증 정리 작업을 배치 설정으로 켜고 끄기

규칙의 기준은 [BE 컨벤션](../../../docs/conventions/backend.md) 9절의 배치 스케줄러 규칙이다. 중분류 '인증 보조'는 [ERD](../../../docs/design/erd.md)의 2절 이름을 따른다. 이 작업은 로그인 토큰·로그인 잠금·이메일 인증 코드·비밀번호 재설정 링크를 함께 다루므로 GLOSSARY의 한 항목으로 좁히지 않고, 소분류 '정리 작업'으로 공통 배치 설정 변경을 나타낸다. 요구사항 ID는 정리하는 데이터의 기능(MVP-A01 이메일 인증, MVP-A02 Refresh 토큰·로그인 실패 기록, MVP-A04 비밀번호 재설정 링크)이고, 이 초안은 그 정리 규칙을 바꾸지 않는다.

## 무엇을 만드는가

- `auth/LoginTokenCleanupJob`에 `@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)`를 단다. 지금은 조건이 없어 dummy 프로필(`etf.batch.enabled: false`)에서도 매일 04:00~04:30에 정리 작업이 돈다.
- 테스트는 `ApplicationContextRunner`로 정리 작업 클래스만 올리고(의존 Service는 Mockito), `etf.batch.enabled=false`일 때와 설정이 없을 때 빈 등록 여부를 확인한다. 같은 방식의 선행 사례는 #126(PR #127)의 `RiskProfileGuestResultCleanupJobTest`다(PR #127이 머지되기 전에는 develop에 없다).

## 수용 기준

- [ ] `etf.batch.enabled: false`면 `LoginTokenCleanupJob`이 등록되지 않는다.
- [ ] 설정이 없으면 `LoginTokenCleanupJob`이 등록된다.
- [ ] 정리 작업 4개(Refresh 토큰, 로그인 실패 기록, 이메일 인증 기록, 비밀번호 재설정 링크)의 실행 시각과 정리 규칙은 그대로다.

## Comments

- 2026-12-11: #126(PR #127)을 하다 찾았다. 범위 밖이라 따로 뗐다.
