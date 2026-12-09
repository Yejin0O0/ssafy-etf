---
요구사항 ID: "MVP-H02"
대분류: "홈"
중분류: "랜딩"
소분류: "큐레이션 캐러셀 (BE)"
기능: "홈 캐러셀 API와 홈 INDEX 정의"
기능 설명: "`GET /api/v1/home/etf-index`를 신설한다. 홈 INDEX 풀(총 8개, `docs/data/home-index.md`)에서 오늘 날짜 기반으로 6개를 순환 선택하고, 각 홈 INDEX에서 순자산 1위 ETF를 뽑아 6장 세트로 반환한다."
제한사항: "요청 파라미터 없음. KST 기준으로 날짜 계산(`clock.withZone(ZoneId.of(\"Asia/Seoul\"))`). 서버 Clock bean은 `Clock.systemUTC()`이므로 변환 반드시 명시. 결측·상장폐지는 제외. 홈 INDEX 선정 조건은 `docs/data/home-index.md`. 코드 상수(enum 또는 yaml). 어드민 UI 없음. 응답 DTO는 ADR 0034 참고. 같은 세트 내 ETF 중복 금지(그날 카드 순서상 앞 카드 우선, 뒤 카드에서 겹치면 다음 순위). 대표 ETF는 요청 시점의 공개본으로 고른다."
접근권한: "비회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: ["#61"]
---

# 홈 캐러셀 API 구현

> 전제: PR #61 머지 (ADR 0033·0034 Accepted, `docs/data/home-index.md` 신설 포함).

## 무엇을 만드는가

### 문서 (같은 PR에서)

- 조건 좁힘(예: 국내 대표지수 상품명 `%200%` 추가로 코리아밸류업·AI코리아 액티브 제외)이 필요한지는 실제 데이터로 매칭을 돌려 보고 `docs/data/home-index.md`를 업데이트

### BE

- 패키지: `com.ssafy.etf.home` 신설 (또는 `etf` 패키지 내 서브)
- `HomeEtfIndexController` — `GET /api/v1/home/etf-index`
- `HomeEtfIndexService` — Clock 주입, 날짜는 **`LocalDate.now(clock.withZone(ZoneId.of("Asia/Seoul")))`로 KST 명시**. 홈 INDEX 풀 크기 N=8 중 시작 인덱스 `Day-of-year mod N` 부터 6개를 cyclic 선택, 각 홈 INDEX의 대표 ETF 조회. 대표 ETF는 그날 카드 순서(1번 → 6번)대로 뽑고, 같은 세트 내 중복 ETF는 뒤 카드에서 다음 순위로 승계 (`home-index.md` 규칙). 대표 ETF는 요청 시점의 공개본으로 고른다
- `HomeEtfIndexMapper` + Mapper XML — 홈 INDEX별 ETF 조회 SQL
- `HomeEtfIndexResponse` DTO — `{ baseDate: LocalDate, items: List<Item> }`, `Item = { homeIndex, ticker, name, assetClass, region }`. 홈 INDEX별 대표 아이콘 매핑은 FE 소관(04)이므로 응답에는 `iconKey`를 넣지 않는다 (FE가 `homeIndex` 값으로 아이콘을 매핑)
- `HomeIndex` enum 또는 yaml 설정 (`docs/data/home-index.md`의 8개와 선정 조건 그대로)
- OpenAPI `@Operation`, `@ApiResponse`, 설명 문구

### 테스트

- Service 단위 테스트: Clock·날짜 주입으로 (DoY mod N) 결과가 결정적임 확인
- **타임존 테스트**: UTC Clock을 한국 자정 직전/직후 시각으로 고정해 `baseDate`가 KST 날짜로 나오는지 확인
- Mapper/SQL 테스트: 각 홈 INDEX 조건으로 순자산 1위가 정확히 나오는지, 결측·상장폐지 제외되는지
- Controller 테스트: 응답 스키마·`baseDate`·`items.length === 6` 확인
- 엣지 케이스 테스트: 특정 홈 INDEX 매칭 0개일 때 — items에 "대표 없음" 표시 (실제 응답 형식은 구현자 결정, 예: `ticker: null`, `name: "오늘은 대표 ETF가 없습니다"`)
- **중복 승계 테스트**: 두 홈 INDEX가 같은 ETF를 1위로 가져올 때 그날 카드 순서상 앞 카드만 그 ETF를 쓰고 뒤 카드는 다음 순위로 가는지 확인. 카드 순서가 반대인 날짜로도 한 번 더 확인
- **공개본 전환 테스트**: 같은 KST 날짜에 공개본 전환 전후로 호출하면 `baseDate`와 홈 INDEX 순서는 같고, 대표 ETF는 각 시점의 공개본 순자산 1위를 따르는지 확인

### FE

- `schema.d.ts` 재생성 (openapi-typescript)
- FE 호출 코드는 04에서 하므로 여기서는 타입만 반영

## 수용 기준

- [ ] `GET /api/v1/home/etf-index` 엔드포인트 동작, 응답 스키마 ADR 0034 기준 (`homeIndex`·ticker·name·assetClass·region)
- [ ] 날짜 계산은 KST 명시(`clock.withZone(Asia/Seoul)`) — UTC 기본 Clock에서도 아침 9시에 세트가 안 바뀌는지 테스트로 확인
- [ ] Clock 주입 테스트로 `(DoY mod 8) → 6개 cyclic 선택` 결과 결정적 확인
- [ ] 같은 날짜·같은 공개본이면 같은 세트가 반환됨 (idempotent). 공개본이 바뀌어도 홈 INDEX 순서는 그대로
- [ ] 결측·상장폐지 ETF는 대표 후보에서 제외
- [ ] 특정 홈 INDEX의 ETF가 0개여도 세트는 6장 유지, 해당 자리에 "대표 없음" 표시
- [ ] 한 세트 안에 같은 ETF가 두 번 이상 나오지 않음 (카드 순서상 앞 카드 우선, 뒤 카드 다음 순위 승계)
- [ ] OpenAPI 문서(Swagger UI)에 `listHomeEtfIndex` 노출
- [ ] `schema.d.ts` 재생성, FE 타입 확인
- [ ] (선택) 실제 데이터로 매칭 돌려본 결과 조건 좁힘이 필요하면 `docs/data/home-index.md` 업데이트

## 시나리오

### 시나리오 A — 오늘의 세트 조회

**Given** 오늘 날짜가 2026-12-08 (Day-of-year 342, 342 mod 8 = 6)
**When** `GET /api/v1/home/etf-index` 호출
**Then** 응답에 `baseDate: "2026-12-08"`과 6장의 items (홈 INDEX 번호 6, 7, 0, 1, 2, 3)가 담긴다. 각 홈 INDEX의 순자산 1위 ETF가 들어있다

### 시나리오 B — 결정적 세트 (Clock 고정)

**Given** Clock이 2026-12-08 00:00:00 KST로 고정됨
**When** 같은 요청을 10번 반복 호출
**Then** 모든 응답이 완전히 동일하다

### 시나리오 C — 홈 INDEX ETF 0개

**Given** "리츠" 홈 INDEX 조건에 매칭되는 ETF가 0개 (데이터 공백)
**When** 요청 호출
**Then** items는 여전히 6장. 리츠 자리에는 "대표 없음" 표시(`ticker: null` 또는 구현한 형식)

### 시나리오 D — 세트 내 중복 금지

**Given** 오늘이 2026-12-08이라 카드 순서가 커버드콜 → 리츠 → 국내 대표지수 → 미국 대표지수 → 반도체 → AI·기술이고, 반도체 1위 ETF가 커버드콜 조건에도 매칭되어 커버드콜 1위이기도 함
**When** 요청 호출
**Then** 앞 카드인 커버드콜 자리에 그 ETF가 들어가고, 반도체 자리에는 그 ETF 대신 **순자산총액 2위**가 들어간다

## 범위 밖

- FE 캐러셀 UI 연동 — 04에서
- 수동 큐레이션 오버라이드
- 캐시 레이어(Redis 등)
- 홈 INDEX별 아이콘 리소스(`iconKey` → SVG 매핑) — FE 소관

## 스코프 쪼개기 가능성

PR #61에서 축 정의·우선순위 규칙·`docs/data/home-index.md`를 이미 처리했기에, 이 이슈는 BE API 구현에 집중한다. 규모가 크지 않으면 분리하지 않는다.

## 의존

- 선행: **PR #61** 머지
