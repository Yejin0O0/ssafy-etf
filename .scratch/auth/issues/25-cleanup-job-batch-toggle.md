---
요구사항 ID: "없음 (BE 컨벤션 9절)"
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

규칙의 기준은 [BE 컨벤션](../../../docs/conventions/backend.md) 9절의 배치 스케줄러 규칙이다.

## 무엇을 만드는가

- `auth/LoginTokenCleanupJob`에 `@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)`를 단다. 지금은 조건이 없어 dummy 프로필(`etf.batch.enabled: false`)에서도 매일 04:00~04:30에 정리 작업이 돈다.
- 같은 규칙을 이미 따르는 `riskprofile/RiskProfileGuestResultCleanupJob`(#126)과 테스트 방식을 맞춘다.

## 수용 기준

- [ ] `etf.batch.enabled: false`면 `LoginTokenCleanupJob`이 등록되지 않는다.
- [ ] 설정이 없으면 `LoginTokenCleanupJob`이 등록된다.
- [ ] 정리 작업 4개(Refresh 토큰, 로그인 실패 기록, 이메일 인증 기록, 비밀번호 재설정 링크)의 실행 시각과 정리 규칙은 그대로다.

## Comments

- 2026-12-11: #126(PR #127)을 하다 찾았다. 범위 밖이라 따로 뗐다.
