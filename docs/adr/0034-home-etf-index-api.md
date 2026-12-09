# 0034. 홈 캐러셀은 전용 BE API `GET /api/v1/home/etf-index`로 제공한다

- 상태: Accepted
- 날짜: 2026-12-08
- 영역: Architecture
- 담당: 기록 없음
- 관련: MVP-H02(홈 캐러셀). 0032(홈 랜딩), 0033(홈 INDEX 분리)의 후속 결정. 0010(code-first API spec), 0015(TanStack Query) 전제

## 맥락

MVP-H02의 "오늘의 INDEX 세트"는 다음 두 계산으로 구성된다:

1. **날짜 기반 세트 결정**: 시작 인덱스 = `(Day-of-year mod 홈 INDEX 풀 크기)`, 그로부터 6개 홈 INDEX 순환 선택. 결정적이고 같은 날짜면 모든 사용자에게 같은 결과.
2. **홈 INDEX별 대표 ETF 선정**: 각 홈 INDEX 조건([`home-index.md`](../data/home-index.md)를 따른다)에 매칭되는 ETF 중 **순자산총액 1위**(결측·상장폐지 제외, MVP-L01 규칙 재사용)를 뽑는다(한 세트 안 중복은 [`home-index.md`](../data/home-index.md#다중-매칭-우선순위)의 다중 매칭 우선순위를 따른다).

둘 다 비즈니스 로직이고 BE가 자연스러운 자리다. FE가 들고 가면 선정 조건·순환 규칙·결측 처리 규칙이 FE 상수로 누수된다.

## 결정

**홈 캐러셀 전용 엔드포인트 `GET /api/v1/home/etf-index`를 신설한다.**

- 요청 파라미터 없음. 서버가 KST 기준 오늘 날짜로 세트를 계산한다. Clock bean은 `Clock.systemUTC()`이므로 날짜 계산은 **반드시** `LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))`처럼 KST를 명시해 구한다(배치의 `@Scheduled(zone = "Asia/Seoul")`와 같은 전제).
- 응답(초안): `{"baseDate": "YYYY-MM-DD", "items": [{"homeIndex": "...", "ticker": "...", "name": "...", "assetClass": "...", "region": "..."}]}`. 정확한 DTO는 구현 이슈에서 확정. 아이콘 매핑은 FE 측 `homeIndex → SVG` 상수로 두고 응답에는 넣지 않는다.
- 홈 INDEX 정의는 BE 상수(Java enum 또는 yaml). [ADR 0033](0033-index-category-separate-from-themes.md).
- OpenAPI 명세는 springdoc 자동 생성(ADR 0010 code-first). FE는 `openapi-typescript`가 `schema.d.ts`에 타입 반영.
- FE는 TanStack Query 키를 고정 `['home-index']`로 두고 `staleTime`으로 하루 단위 갱신을 관리한다(ADR 0015). 날짜를 키에 넣지 않는다: 브라우저 `new Date()`는 사용자 단말 시계·타임존에 따라 서버 KST와 어긋날 수 있다. "오늘의 세트인지" 판단·표시는 응답의 `baseDate`로만 한다.
- `staleTime`은 데이터를 오래됐다고 표시만 하고 스스로 다시 조회하지 않는다. 그래서 화면을 켜 둔 채 KST 자정을 넘겨도 새 세트를 받도록 `staleTime: 1시간`과 `refetchInterval: 1시간`을 함께 둔다. 탭이 백그라운드에 있으면 주기 조회를 멈추고(`refetchIntervalInBackground: false`, 기본값), 다시 돌아오면 `refetchOnWindowFocus`(기본값)로 오래된 데이터를 바로 다시 조회한다. 날짜가 바뀐 뒤 새 세트가 보이기까지 최대 1시간 늦을 수 있다.

## 검토한 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| **(2) 전용 BE API 신설 (채택)** | 기존 API에 영향 0. 테이블은 READ만. BE 테스트 결정적(Clock 주입). FE Vue Query 캐시 키 하나로 심플. code-first API spec(0010)와 정합 | 새 컨트롤러·Mapper·DTO·Mapper XML·테스트 신설. Day-of-year 계산에서 `Clock.systemUTC()` 기본을 KST로 돌려 쓰는 코드를 깜빡하면 세트가 KST 아침 9시에 바뀌는 버그가 생긴다 |
| (1) FE 전용 + 기존 `/etfs` 목록 API 재사용 | BE 신규 코드 0 | MVP-L01 일반 목록 API가 아직 미구현 → 선행 의존성. 홈 INDEX 조건·결측 처리가 FE로 누수. FE가 홈 INDEX마다 1번씩 호출(최대 8번) |
| (3) 하이브리드: BE는 ticker 배열, FE가 상세 재조회 | BE 쪽 로직 가벼움 | N+1 호출 패턴. 어떤 기존 패턴과도 맞지 않음. 테스트 2단계 |

## 결과

- 신규 패키지(예: `com.ssafy.etf.home`) 또는 기존 `etf` 패키지 안에 `HomeEtfIndexController`, `HomeEtfIndexService`, `HomeEtfIndexMapper`, Mapper XML, 응답 DTO를 신설한다. 정확한 패키지 구조는 구현 이슈에서 결정.
- Clock bean 주입 패턴은 PR #48 `InterestEtfService`가 이미 쓰고 있다. 그대로 재사용하되 KST 명시(`clock.withZone(ZoneId.of("Asia/Seoul"))`)는 빠뜨리지 않는다. 테스트에서 Clock·ZoneId 고정.
- 홈 INDEX 조건의 상품명 LIKE 매칭은 KRX 원본 상품명 변경에 취약하다. 매칭 실패(홈 INDEX의 ETF 0개) 시 MVP-H02의 "오늘은 대표 ETF가 없습니다" fallback으로 흡수한다.
- [`docs/data/home-index.md`](../data/home-index.md)는 이 ADR과 같은 PR에서 신설한다.

## 다시 검토할 조건

- 동일 날짜 세트를 캐시 레이어(Redis 등)로 끌어올려야 할 트래픽이 생길 때
- 홈 INDEX별 대표 ETF 선정을 운영이 수동 오버라이드해야 할 요구가 생길 때 → 수동 큐레이션 레이어 추가 검토

(홈 INDEX 개수 자체의 관리 방식 전환 조건은 [ADR 0033](0033-index-category-separate-from-themes.md)에 둔다.)

## 변경 이력

- 2026-12-08: 작성 후 바로 Accepted로 채택. 서버 Clock bean이 `Clock.systemUTC()`임을 명시하고 KST 변환을 결정에 포함. TanStack Query 키를 `['home-index', today]`에서 고정 `['home-index']`로 바꿔 사용자 단말 시계·타임존 영향을 차단. 용어 "INDEX 카테고리" → "홈 INDEX", 응답 필드 `category`/`iconKey` 삭제·`homeIndex`로 교체. "20개 넘으면 DB 전환" 조건은 중복이므로 [ADR 0033](0033-index-category-separate-from-themes.md)에만 둔다. 정의 파일 경로도 `docs/data/home-index.md`.
- 2026-12-09: `staleTime`만으로는 자정이 지나도 다시 조회하지 않으므로 `refetchInterval`과 포커스 복귀 재조회 규칙을 추가.
