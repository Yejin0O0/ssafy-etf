---
요구사항 ID: "MVP-D03, MVP-D05, MVP-D06"
대분류: "ETF 상세"
중분류: "상세 조회"
소분류: "화면 공통"
기능: "수집 칼럼이 생긴 뒤 상세 빈칸 채우기"
기능 설명: "구성종목 공개 범위, 최근 12개월 분배율, 위험 수준 계산 기간 날짜를 상세 화면에 붙인다."
제한사항: "구성 공개 범위와 분배율 칼럼은 #250이 더한다(etf·etf_staging의 holdings_count, holdings_disclosure_policy, distribution_rate). 위험 수준 계산 기간은 V15 calc_period_start·calc_period_end다."
접근권한: "전체 사용자"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: [03, 04, 05, "#216", "#230", "#250"]
---

# 수집 칼럼이 생긴 뒤 상세 빈칸 채우기

## 무엇을 만드는가

- 구성종목(MVP-D03): 공개 범위(`holdings.disclosure.policy`)가 'all'이 아니거나 전체 종목 수(`holdings.count`)가 받은 종목 수보다 크면 '운용사가 일부만 공개했어요'를 띄운다. `policy`와 `count`가 둘 다 없으면 안내 없이 '공개된 구성종목 N개'만 보인다([필드 매핑](../../../docs/data/field-mapping.md)).
- 분배금(MVP-D06): 최근 12개월 분배율(`ttm_distribute_rt_pct`)을 보인다.
- 위험 수준(MVP-D05 보충): 주간 수익률이 52~155개면 계산에 쓴 가장 오래된 주간 종가부터 가장 최근 주간 종가까지의 날짜를 설명과 함께 보인다.

## 수용 기준

- [ ] 공개 범위가 'all'이 아니거나 전체 종목 수가 받은 수보다 큰 ETF에 '운용사가 일부만 공개했어요'가 보인다. 둘 다 아니면 보이지 않는다.
- [ ] `policy`와 `count`가 모두 없는 ETF에는 안내가 없고 '공개된 구성종목 N개'만 보인다.
- [ ] 분배율이 있는 ETF는 최근 12개월 분배율이 보이고, 없으면 결측 사유대로 보인다.
- [ ] 대체 기준(52~155주) ETF의 설명에 계산 기간 날짜가 함께 보인다.

## Comments

- 2026-12-14 (#230): 위험 수준 계산 기간은 `etf_risk_level`·`_staging`의 `calc_period_start`·`calc_period_end`(V15)로 정했다. σ로 계산한 경우(156개 포함)에 채우고, 자산 분류 대체 기준과 미확인은 비어 있다. 이 초안은 응답과 화면만 붙인다.
- 2026-12-14 grill: 칼럼 이름과 위치는 명남이 정한다. 칼럼이 확정되면 `_status`를 `ready-for-agent`로 바꾼다.
- 2026-12-14 (#250): 구성 공개 범위는 `etf.holdings_count`(ETFro `holdings.count`, 정수)와 `etf.holdings_disclosure_policy`(`holdings.disclosure.policy` 원본 문자열), 최근 12개월 분배율은 `etf.distribution_rate`(`distributions.ttm_distribute_rt_pct`, 퍼센트 저장이라 API에서 ÷100)다. 세 칼럼 모두 NULL은 미확인이고 숫자 0은 0이다. 더미 데이터는 NULL이라 이 초안에서 보여 줄 경우를 채운다.
- 2026-12-14 (#250 PR 리뷰): 일부 공개 판정 규칙 두 가지.
  - `holdings_disclosure_policy`는 원본 대소문자 그대로 저장한다. 'all'과는 대소문자를 무시하고 비교한다(`ALL`·`All`도 전체 공개로 본다).
  - '받은 종목 수'는 `etf_holding`에서 `is_cash_or_derivative = false`인 행 수로 센다. ETFro `rank`가 없던 행은 `holdings.count` 밖의 행인데 저장할 때 순위를 새로 매겨 따로 가릴 수 없고, 현금·파생 행으로 저장된다(field-mapping 전체 구성종목 행, #216). 전체 행 수로 세면 이 행만큼 받은 수가 커져 일부 공개를 놓친다. #251 실측(C15)으로 이름의 '선물'은 판정에서 빠진다(etf-data/11). etf-data/11이 들어가기 전에는 순위가 있는 상장 선물 ETF·ETN 행도 현금·파생으로 저장되어 받은 수가 작게 세어지고 일부 공개로 잘못 볼 수 있으니, etf-data/11 뒤에 시작하거나 시연 ETF로 확인한다.
