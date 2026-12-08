---
요구사항 ID: "MVP-H02"
대분류: "홈"
중분류: "랜딩"
소분류: "큐레이션 캐러셀 (BE)"
기능: "홈 캐러셀 API와 INDEX 카테고리 정의"
기능 설명: "`GET /api/v1/home/etf-index`를 신설한다. INDEX 카테고리 풀(총 8개)에서 오늘 날짜 기반으로 6개를 순환 선택하고, 각 카테고리에서 순자산 1위 ETF를 뽑아 6장 세트로 반환한다. INDEX 카테고리 정의 문서를 함께 신설한다."
제한사항: "요청 파라미터 없음. KST 기준 Clock bean 주입으로 결정적 테스트. 결측·상장폐지는 제외. 카테고리 조건은 코드 상수(enum 또는 yaml). 어드민 UI 없음. 응답 DTO는 ADR 0034 초안 참고."
접근권한: "비회원"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: ["#61"]
---

# 홈 캐러셀 API와 INDEX 카테고리 정의

> 전제: PR #61 머지. ADR 0033·0034의 설계가 전제.

## 무엇을 만드는가

### 문서 (같은 PR에서)

- `docs/data/index-categories.md` 신설. 8개 INDEX 카테고리의 표시 이름과 선정 조건(asset_path / themes / 상품명 LIKE)을 표로 명시
- "국내 대표지수" 조건 좁힘 여부(상품명 `%200%` 추가 여부)를 이 PR에서 **확정** — 코리아밸류업·AI코리아 액티브가 섞여 들어오는 리스크 평가
- 한 ETF가 여러 카테고리에 매칭될 때 **우선순위 규칙** 확정
- ADR 0033(INDEX 카테고리 ≠ themes)·ADR 0034(홈 전용 API) 상태를 Proposed → Accepted로 승격 + `docs/adr/README.md` 반영

### BE

- 패키지: `com.ssafy.etf.home` 신설 (또는 `etf` 패키지 내 서브)
- `HomeEtfIndexController` — `GET /api/v1/home/etf-index`
- `HomeEtfIndexService` — Clock 주입, 카테고리 풀 크기 N=8 중 시작 인덱스 `Day-of-year mod N` 부터 6개를 cyclic 선택, 각 카테고리의 대표 ETF 조회
- `HomeEtfIndexMapper` + Mapper XML — 카테고리 조건별 ETF 조회 SQL
- `HomeEtfIndexResponse` DTO — `{ baseDate: LocalDate, items: List<Item> }`, `Item = { category, ticker, name, assetClass, region }`. 카테고리별 대표 아이콘 매핑은 FE 소관(04)이므로 응답에는 `iconKey`를 넣지 않는다 (FE가 `category` 값으로 아이콘을 매핑)
- `IndexCategory` enum 또는 yaml 설정
- OpenAPI `@Operation`, `@ApiResponse`, 설명 문구
- 애플리케이션 전역 타임존 KST 명시 확인(기존 설정 확인)

### 테스트

- Service 단위 테스트: Clock·날짜 주입으로 (DoY mod N) 결과가 결정적임 확인
- Mapper/SQL 테스트: 각 카테고리 조건으로 순자산 1위가 정확히 나오는지, 결측·상장폐지 제외되는지
- Controller 테스트: 응답 스키마·`baseDate`·`items.length === 6` 확인
- 엣지 케이스 테스트: 특정 카테고리 매칭 0개일 때 — items에 "대표 없음" 표시 (실제 응답 형식은 구현자 결정, 예: `ticker: null`, `name: "오늘은 대표 ETF가 없습니다"`)

### FE

- `schema.d.ts` 재생성 (openapi-typescript)
- FE 호출 코드는 04에서 하므로 여기서는 타입만 반영

## 수용 기준

- [ ] `docs/data/index-categories.md` 신설, 8개 카테고리 조건 명시
- [ ] "국내 대표지수" 조건 좁힘 결정 반영
- [ ] 다중 매칭 우선순위 규칙 명시
- [ ] `GET /api/v1/home/etf-index` 엔드포인트 동작, 응답 스키마 ADR 0034 초안 기준
- [ ] Clock 주입 테스트로 `(DoY mod 8) → 6개 cyclic 선택` 결과 결정적 확인
- [ ] ADR 0033·0034 Accepted 승격 및 `docs/adr/README.md` 반영
- [ ] 같은 날짜에 호출하면 같은 세트가 반환됨 (idempotent)
- [ ] 결측·상장폐지 ETF는 대표 후보에서 제외
- [ ] 특정 카테고리의 ETF가 0개여도 세트는 6장 유지, 해당 자리에 "대표 없음" 표시
- [ ] OpenAPI 문서(Swagger UI)에 `listHomeEtfIndex` 노출
- [ ] `schema.d.ts` 재생성, FE 타입 확인

## 시나리오

### 시나리오 A — 오늘의 세트 조회

**Given** 오늘 날짜가 2026-12-08 (Day-of-year 342, 342 mod 8 = 6)
**When** `GET /api/v1/home/etf-index` 호출
**Then** 응답에 `baseDate: "2026-12-08"`과 6장의 items (카테고리 인덱스 6, 7, 0, 1, 2, 3)가 담긴다. 각 카테고리의 순자산 1위 ETF가 들어있다

### 시나리오 B — 결정적 세트 (Clock 고정)

**Given** Clock이 2026-12-08 00:00:00 KST로 고정됨
**When** 같은 요청을 10번 반복 호출
**Then** 모든 응답이 완전히 동일하다

### 시나리오 C — 카테고리 ETF 0개

**Given** "리츠" 카테고리 조건에 매칭되는 ETF가 0개 (데이터 공백)
**When** 요청 호출
**Then** items는 여전히 6장. 리츠 자리에는 "대표 없음" 표시(`ticker: null` 또는 구현한 형식)

## 범위 밖

- FE 캐러셀 UI 연동 — 04에서
- 수동 큐레이션 오버라이드
- 캐시 레이어(Redis 등)
- 카테고리별 아이콘 리소스(`iconKey` → SVG 매핑) — FE 소관

## 스코프 쪼개기 가능성

규모가 크다고 판단되면 아래 두 이슈로 분리할 수 있다 (현재는 한 이슈로 두되 PR에서 리뷰어가 요청하면 분리).

- **03-a 카테고리 정의·문서**: `docs/data/index-categories.md`, `IndexCategory` enum, 다중 매칭 우선순위 규칙, 국내 대표지수 조건 확정
- **03-b API 구현**: Controller·Service·Mapper·테스트·OpenAPI

## 의존

- 선행: **PR #61** 머지
