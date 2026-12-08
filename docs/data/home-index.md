# 홈 INDEX

> 홈 캐러셀([MVP-H02](../requirements/home.md#mvp-h02-홈-캐러셀-오늘의-index-세트))이 매일 바뀌어 보여주는 분류 축 목록과 선정 조건을 모은다. 분류 태그의 테마와는 다른 체계다([ADR 0033](../adr/0033-index-category-separate-from-themes.md)). SQL·쿼리 수준 조건을 여기에 모아 두고, 요구사항 문서(`home.md`)에는 규칙 수준만 둔다.

## 축 목록과 선정 조건 (MVP, 8개)

각 ETF가 "그 축에 속한다"고 판정하는 조건이다. 조건을 통과한 ETF 중 **순자산총액 1위**(결측·상장폐지 제외, MVP-L01 규칙 재사용)가 그날 그 축의 대표가 된다. 사용하는 ETF 컬럼은 `docs/data/classification.md` 참고.

| # | 홈 INDEX | 선정 조건 |
| --- | --- | --- |
| 1 | 국내 대표지수 | `isMarketRepresentative = true` AND `region = '국내'` |
| 2 | 미국 대표지수 | `region = '미국'` AND 상품명 LIKE `%S&P500%` OR 상품명 LIKE `%나스닥100%` |
| 3 | 반도체 | `themes` 배열이 `'반도체'`를 포함 |
| 4 | AI·기술 | `themes` 배열이 `'AI·기술'`를 포함 |
| 5 | 2차전지 | `themes` 배열이 `'2차전지'`를 포함 |
| 6 | 국내 채권 | `asset_path` LIKE `'채권 > 국공채%'` AND `isShortTermCash = false` |
| 7 | 커버드콜 | 상품명 LIKE `%커버드콜%` |
| 8 | 리츠 | `asset_path` LIKE `'부동산%'` |

- **1번**은 `isMarketRepresentative`(배수 1·커버드콜 제외 포함, [분류 규칙](classification.md))를 그대로 재사용한다. `market_path`는 지역(`region`)을 뽑는 필드이고 축 판정에 쓰지 않는다.
- **2번**은 `asset_path`가 "주식 > 해외"가 아닌 "주식 > 시장대표 > 시장대표"에 들어가는 상품(TIGER 미국S&P500 등)까지 포함하기 위해 `region`으로 좁히고 상품명으로 전략을 고른다. 상품명 매칭은 KRX 원본 변경에 취약하므로, 매칭 실패는 "대표 없음" fallback으로 흡수한다.
- **3·4·5번**의 테마 이름은 `themes` 사전(`docs/data/classification.md`)과 **글자까지 같아야** 한다. 사전이 바뀌면 이 표도 같이 고친다.

## 다중 매칭 우선순위

한 ETF가 둘 이상의 홈 INDEX에 매칭될 수 있다(예: 테마 반도체 + 상품명 커버드콜). 한 날의 세트 안에서 같은 ETF가 두 번 이상 나오지 않도록, 아래 두 규칙을 적용한다.

1. **축 우선순위**: 위 표의 번호가 작은 축이 먼저 그 ETF를 쓴다(1 → 8). 이 순서는 "자산 유형의 명확한 쪽부터"의 직관으로 고정한다.
2. **같은 날 세트 안 중복 금지**: 한 축의 대표를 뽑은 뒤, 뒤 축에서 같은 ETF가 1위라면 **순자산총액 다음 순위**로 넘긴다. 다음 순위도 없으면 해당 축 자리는 "오늘은 대표 ETF가 없습니다".

## 다시 검토할 조건

- 홈 INDEX 개수가 20개를 넘으면 enum·yaml·이 문서로 관리하기 번거로워진다. 어드민 UI 또는 DB 테이블로 전환하는 걸 검토([ADR 0033](../adr/0033-index-category-separate-from-themes.md)).
- 선정 조건이 매칭 실패(카테고리 ETF 0개)를 반복적으로 내면 조건을 다시 본다. 예: "국내 대표지수"에 코리아밸류업·AI코리아 액티브가 섞여 들어오면 상품명 `%200%` 추가로 좁힌다.

## 변경 이력

- 2026-12-08: 작성. [ADR 0033](../adr/0033-index-category-separate-from-themes.md)·[ADR 0034](../adr/0034-home-etf-index-api.md)·[MVP-H02](../requirements/home.md#mvp-h02-홈-캐러셀-오늘의-index-세트)와 함께 추가.
