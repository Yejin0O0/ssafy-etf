---
요구사항 ID: "MVP-T12"
대분류: "투자성향 테스트"
중분류: "결과"
소분류: "용어"
기능: "GLOSSARY '비회원 임시 결과' 중복 정리"
기능 설명: "GLOSSARY.md에 두 번 있는 '비회원 임시 결과' 항목을 하나로 합쳐 뜻과 코드 표기가 한곳에만 있게 한다."
제한사항: "용어의 뜻(24시간 두고, 결과 이전, sessionStorage의 비회원 결과와 다름)은 바꾸지 않는다. 문서만 고친다."
접근권한: "없음 (문서)"
기획범위: "MVP"
_status: needs-triage
_blocked_by: []
---

# GLOSSARY '비회원 임시 결과' 중복 정리

## 무엇을 만드는가

- [GLOSSARY.md](../../../GLOSSARY.md)의 '투자 성향 테스트' 절(코드 `resultId`)과 '투자 성향 테스트 (코드 표기)' 절(코드 `guestResult`, ID는 `resultId`)에 같은 용어가 두 번 있다. 하나로 합친다.
- 남길 항목에는 두 설명을 합친다: 서버가 채점해 24시간 두는 결과, 로그인 뒤 [저장]을 고르면 `resultId`로 계정에 옮긴다(결과 이전), 24시간이 지나면 지운다(MVP-T12 보충), 브라우저 sessionStorage의 비회원 결과와 수명이 다르다.
- 코드 표기는 지금 코드에 맞춘다: `guestResult`(테이블 `risk_profile_guest_result`, 정리 `cleanUpGuestResults`), ID는 `resultId`. `_Avoid_: 게스트 결과`는 남긴다.

## 수용 기준

- [ ] GLOSSARY.md에 `**비회원 임시 결과**:` 항목이 하나만 있다.
- [ ] 남은 항목에 24시간 보관·결과 이전·정리·sessionStorage 결과와의 차이, `guestResult`·`resultId` 코드 표기, `_Avoid_: 게스트 결과`가 모두 있다.
- [ ] 이 항목을 가리키던 문서 링크가 깨지지 않는다(CI 내부 링크 검사 통과).

## Comments

- 2026-12-11: #126(PR #127)을 하다 찾았다. 범위 밖이라 따로 뗐다.
