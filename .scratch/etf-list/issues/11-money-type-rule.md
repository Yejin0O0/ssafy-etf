---
요구사항 ID: "MVP-L01, MVP-W03"
대분류: "ETF 목록"
중분류: "목록 표시"
소분류: "행 구성"
기능: "목록 행 금액 타입 규칙 정리"
기능 설명: "일반 목록과 관심 ETF 목록 행의 순자산총액·종가를 어떤 Java 타입으로 다룰지 정하고, 두 목록과 API 규약을 그 결정에 맞춘다."
제한사항: "두 목록의 행 필드 이름·타입은 같게 유지한다. DB 컬럼(BIGINT)과 결측 null의 뜻은 바꾸지 않는다. float·double은 쓰지 않는다."
접근권한: "전체 사용자"
기획범위: "MVP"
_status: needs-triage
_blocked_by: ["#60"]
---

# 목록 행 금액 타입 규칙 정리

## 무엇을 만드는가

API 규약 4절 '금액'은 "BE는 금액과 비율을 `BigDecimal`로 처리하고, `float`과 `double`을 쓰지 않는다"고 정한다. 그런데 일반 목록(`EtfListItem`, `EtfListRow`, #60)과 관심 ETF 목록(`InterestEtfListItem`, `InterestEtfListRow`, #46)은 `netAssets`·`closePrice`를 `Long`으로 둔다. 두 값은 DB `BIGINT`에서 읽는 정수 원화라 `Long`으로 정확하지만, 규약 문구와 맞지 않는다(PR #63 CodeRabbit 지적).

팀이 둘 중 하나를 고른다.

| 선택지 | 할 일 | 영향 |
| --- | --- | --- |
| A. 예외를 규약에 적는다 | API 규약 4절에 "DB 정수 컬럼에서 읽는 원 단위 금액은 `Long`을 허용한다. `float`·`double`은 쓰지 않는다"를 추가한다 | 코드 변경 없음. OpenAPI 타입 `integer`(int64) 유지 |
| B. 두 목록을 함께 `BigDecimal`로 바꾼다 | 네 행 타입의 `netAssets`·`closePrice`를 `BigDecimal`로 바꾸고 `schema.d.ts`를 다시 생성한다 | OpenAPI 타입이 `number`로 바뀐다. FE 타입은 둘 다 `number`라 사용처 영향은 작다 |

상세·추천 카드처럼 이후에 생기는 ETF 응답도 고른 규칙을 따른다.

## 수용 기준

- [ ] API 규약 4절 '금액'에 정수 원화 금액의 Java 타입 규칙이 한 가지로 적혀 있다.
- [ ] 일반 목록과 관심 ETF 목록 행의 `netAssets`·`closePrice`가 그 규칙의 타입이고, 두 목록의 타입이 같다.
- [ ] 결측 금액은 두 목록 모두 `null`로 응답한다.
- [ ] B를 고르면 `schema.d.ts`를 다시 생성했고 FE `type-check`가 통과한다.

## Comments

- 2026-12-08: PR #63(일반 목록 API) CodeRabbit Nitpick에서 나왔다. 관심 ETF 목록(#46)과 행 타입을 맞추려고 #63은 `Long`을 유지했고, 규칙 결정은 이 초안으로 넘겼다.
- 2026-12-09: PR #83(목록 정렬)이 일반 목록 행에 `tradeValue`(거래대금, DB `BIGINT` 원 단위)를 `Long`으로 더했다. 같은 CodeRabbit 지적이 다시 나와, 이 초안의 대상에 `EtfListItem`·`EtfListRow`의 `tradeValue`도 포함한다.
