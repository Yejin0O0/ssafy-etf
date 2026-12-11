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

- [GLOSSARY.md](../../../GLOSSARY.md)의 '투자 성향 테스트' 절(ID `resultId`)과 '투자 성향 테스트 (코드 표기)' 절(코드 `guestResult`, ID는 `resultId`)에 같은 용어가 두 번 있다. 하나로 합친다.
- 남길 항목에는 두 설명을 합친다: 서버가 채점해 24시간 두는 결과, 로그인 뒤 [저장]을 고르면 `resultId`로 계정에 옮긴다(결과 이전), 이전하지 않은 결과는 만든 지 24시간이 지나면 만료되어 이전할 수 없다, 만료된 결과와 이전한 지 24시간이 지난 기록은 하루 1회 정리에서 지운다(그래서 만료 뒤 다음 정리까지 DB에 남을 수 있다, MVP-T12 보충), 브라우저 sessionStorage의 비회원 결과(`riskProfile.guestResult`)와 수명이 다르다.
- 서버 결과는 `risk_profile_guest_result` 테이블과 `resultId`로 표기한다. 브라우저 보관 결과의 키 `riskProfile.guestResult`와 구분한다. `_Avoid_: 게스트 결과`는 남긴다.

## 수용 기준

- [ ] GLOSSARY.md에 `**비회원 임시 결과**:` 항목이 하나만 있다.
- [ ] 남은 항목에 결과 이전, 24시간 만료(이전 거부)와 하루 1회 정리(삭제)의 구분, sessionStorage의 `riskProfile.guestResult`와 서버의 `risk_profile_guest_result`·`resultId` 구분, `_Avoid_: 게스트 결과`가 모두 있다.
- [ ] 이 항목을 가리키던 문서 링크가 깨지지 않는다(CI 내부 링크 검사 통과).

## Comments

- 2026-12-11: #126(PR #127)을 하다 찾았다. 범위 밖이라 따로 뗐다.
