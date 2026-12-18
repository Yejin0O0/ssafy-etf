# 요구사항

> 원본: 노션 「🧱 기능 명세 · Feature Docs」 (2026-12-03 내보내기에서 이전)

노션 기능 명세 DB의 `2026 MVP` 행(52개)을 대분류별로 옮겼다. 옛 기획 행(HOME·SEARCH·COMPARE·PLAN, F01~F10, N01~N03)은 옮기지 않았다. 커뮤니티 행(MVP-C01~C16)은 2026-12-07에 옮겼고, 그중 C13 신고·숨김은 범위에서 뺐다. 회원 페이지·팔로우(MVP-C17~C21)는 2026-12-08 grill로 더했다. 홈(MVP-H01~H03)도 2026-12-08 grill로 더하면서 `/`를 ETF 입문자용 랜딩으로 바꿨다([ADR 0032](../adr/0032-home-is-landing.md)). 닉네임 변경(MVP-A11)은 2026-12-15에 더했다. ETF 비교(CMP-01~03)는 2026-12-17 grill로 더했다. MVP 밖이라 ID 접두어로 `CMP-`를 쓰고, 상세의 MVP-D10은 CMP-03으로 옮겼다. ETF 소식(UPD-01~07)은 2026-12-18 grill로 더했다. 역시 MVP 밖이라 `UPD-`를 쓴다.

- `기획 범위: MVP` — 이번 개발 범위
- `기획 범위: Next` — 다음 단계

항목마다 상태 표시는 두지 않는다(노션에서 옮긴 `상태: Draft`는 2026-12-06에 지웠다). 이 폴더 전체가 [유지] 문서이고, 아직 정하지 않은 규칙은 항목의 '미정' 문구와 [미결 목록](../../etf-docs-open-items.md#2-미결-목록)으로 확인한다.

ID 접두어는 `MVP-`다. MVP 밖에서 새로 생긴 대분류는 대분류 접두어를 쓴다(비교 `CMP-`, ETF 소식 `UPD-`). 기존 대분류의 Next 항목(MVP-D11 등)은 `MVP-`를 그대로 쓴다. 항목은 `### MVP-ID 이름`(비교는 `### CMP-ID 이름`, ETF 소식은 `### UPD-ID 이름`) 아래 기능 설명 → 제한사항 → 접근권한 → 중분류 → 소분류 → 기획 범위 순서로 쓴다. 규칙은 제한사항에 넣고 그 앞에 문단을 두지 않는다. 여러 ID에 걸치거나 길어서 따로 둘 규칙은 관련 ID 아래 `#### MVP-ID 공통: 주제`(한 ID면 `보충`) 하위 절로 둔다. 잠금·쿼리 같은 구현 방식은 요구사항에 쓰지 않고 규약이나 설계에 둔다.

| 대분류 | 파일 | MVP | Next |
|---|---|---|---|
| 홈 | [home.md](home.md) | 3 | 0 |
| 인증 | [auth.md](auth.md) | 6 | 4 |
| ETF 목록 | [etf-list.md](etf-list.md) | 8 | 2 |
| ETF 검색 | [etf-search.md](etf-search.md) | 2 | 0 |
| ETF 상세 | [etf-detail.md](etf-detail.md) | 9 | 4 |
| 투자성향 테스트 | [risk-profile.md](risk-profile.md) | 12 | 0 |
| 관심 ETF | [interest-etf.md](interest-etf.md) | 4 | 0 |
| 커뮤니티 | [community.md](community.md) | 14 | 6 |
| 비교 | [compare.md](compare.md) | 0 | 3 |
| ETF 소식 | [updates.md](updates.md) | 0 | 7 |
