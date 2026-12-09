# 홈 INDEX

> 홈 캐러셀([MVP-H02](../requirements/home.md#mvp-h02-홈-캐러셀-오늘의-index-세트))이 매일 바뀌어 보여주는 분류 축 목록과 선정 조건을 모은다. 분류 태그의 테마와는 다른 체계다([ADR 0033](../adr/0033-index-category-separate-from-themes.md)). SQL·쿼리 수준 조건을 여기에 모아 두고, 요구사항 문서(`home.md`)에는 규칙 수준만 둔다.

## 축 목록과 선정 조건 (MVP, 8개)

각 ETF가 "그 축에 속한다"고 판정하는 조건이다. 조건을 통과한 ETF 중 **순자산총액 1위**(결측·상장폐지 제외, MVP-L01 규칙 재사용)가 그날 그 축의 대표가 된다. 사용하는 ETF 컬럼은 `docs/data/classification.md` 참고.

| # | 홈 INDEX | 선정 조건 |
| --- | --- | --- |
| 1 | 국내 대표지수 | `isMarketRepresentative = true` AND `region = 'DOMESTIC'` |
| 2 | 미국 대표지수 | `region = 'US'` AND (상품명 LIKE `%S&P500%` OR 상품명 LIKE `%나스닥100%`) |
| 3 | 반도체 | `themes` 배열이 `'반도체'`를 포함 |
| 4 | AI·기술 | `themes` 배열이 `'AI·기술'`를 포함 |
| 5 | 2차전지 | `themes` 배열이 `'2차전지'`를 포함 |
| 6 | 국내 채권 | `region = 'DOMESTIC'` AND `asset_path` LIKE `'채권 > 국공채%'` AND `isShortTermCash = false` |
| 7 | 커버드콜 | 상품명 LIKE `%커버드콜%` |
| 8 | 리츠 | `asset_path` LIKE `'부동산%'` |

- `region`은 저장 코드값(`DOMESTIC`·`US`·`OTHER_OVERSEAS`, [ERD](../design/erd.md))으로 비교한다. 화면 표시명(국내·미국)으로 비교하지 않는다.
- **1번**은 `isMarketRepresentative`(배수 1·커버드콜 제외 포함, [분류 규칙](classification.md))를 그대로 재사용한다. `market_path`는 지역(`region`)을 뽑는 필드이고 축 판정에 쓰지 않는다.
- **2번**은 `asset_path`가 "주식 > 해외"가 아닌 "주식 > 시장대표 > 시장대표"에 들어가는 상품(TIGER 미국S&P500 등)까지 포함하기 위해 `region`으로 좁히고 상품명으로 전략을 고른다. 상품명 매칭은 KRX 원본 변경에 취약하므로, 매칭 실패는 "대표 없음" fallback으로 흡수한다.
- **3·4·5번**의 테마 이름은 `themes` 사전(`docs/data/classification.md`)과 **글자까지 같아야** 한다. 사전이 바뀌면 이 표도 같이 고친다.

## 공개본과 대표 ETF

- 대표 ETF는 요청 시점의 **공개본**으로 고른다([데이터 파이프라인](../design/data-pipeline.md)). 공개본은 날짜 중간(거래일 13:00 무렵)에 바뀔 수 있다.
- 따라서 같은 KST 날짜에도 공개본 전환 전후로 대표 ETF가 한 번 바뀔 수 있다. 홈 INDEX 순서(세트 구성)는 KST 날짜로만 정하므로 바뀌지 않는다.
- 같은 시점의 요청은 모든 사용자에게 같은 결과를 준다. 날짜별로 공개본을 고정하는 별도 저장은 두지 않는다.

## 다중 매칭 우선순위

한 ETF가 둘 이상의 홈 INDEX에 매칭될 수 있다(예: 테마 반도체 + 상품명 커버드콜). 한 날의 세트 안에서 같은 ETF가 두 번 이상 나오지 않도록, 아래 두 규칙을 적용한다.

1. **카드 순서 우선**: 그날 세트의 카드 순서(1번 카드 → 6번 카드)대로 대표를 뽑는다. 앞 카드가 먼저 그 ETF를 쓴다([MVP-H02](../requirements/home.md#mvp-h02-홈-캐러셀-오늘의-index-세트)). 위 표의 번호 순서가 아니다. 예: 2026-12-08 세트는 커버드콜 → 리츠 → 국내 대표지수 → 미국 대표지수 → 반도체 → AI·기술 순이므로, 두 축의 1위가 같으면 커버드콜 카드가 그 ETF를 쓴다.
2. **같은 날 세트 안 중복 금지**: 앞 카드의 대표를 뽑은 뒤, 뒤 카드에서 같은 ETF가 1위라면 **순자산총액 다음 순위**로 넘긴다. 다음 순위도 없으면 해당 카드 자리는 "오늘은 대표 ETF가 없습니다".

## 다시 검토할 조건

- 홈 INDEX 개수가 20개를 넘으면 enum·yaml·이 문서로 관리하기 번거로워진다. 어드민 UI 또는 DB 테이블로 전환하는 걸 검토([ADR 0033](../adr/0033-index-category-separate-from-themes.md)).
- 선정 조건이 매칭 실패(홈 INDEX에 매칭되는 ETF 0개)를 반복적으로 내면 조건을 다시 본다. 예: "국내 대표지수"에 코리아밸류업·AI코리아 액티브가 섞여 들어오면 상품명 `%200%` 추가로 좁힌다.

## 변경 이력

- 2026-12-08: 작성. [ADR 0033](../adr/0033-index-category-separate-from-themes.md)·[ADR 0034](../adr/0034-home-etf-index-api.md)·[MVP-H02](../requirements/home.md#mvp-h02-홈-캐러셀-오늘의-index-세트)와 함께 추가.
- 2026-12-09: `region` 조건을 저장 코드값으로 고침. 미국 대표지수 상품명 조건을 괄호로 묶고 국내 채권에 지역 조건을 추가. 중복 우선순위를 표 번호 순에서 카드 순서로 바꿔 MVP-H02와 맞춤. 공개본 전환 때 대표 ETF가 바뀔 수 있음을 명시.
