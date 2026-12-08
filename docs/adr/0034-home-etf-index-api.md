# 0034. 홈 캐러셀은 전용 BE API `GET /api/v1/home/etf-index`로 제공한다

- 상태: Proposed
- 날짜: 2026-12-08
- 영역: Architecture
- 담당: 기록 없음
- 관련: MVP-H02(홈 캐러셀). 0032(홈 랜딩), 0033(INDEX 카테고리 분리)의 후속 결정. 0010(code-first API spec), 0015(TanStack Query) 전제

## 맥락

MVP-H02의 "오늘의 세트"는 다음 두 계산으로 구성된다:

1. **날짜 기반 세트 결정**: 시작 인덱스 = `(Day-of-year mod 카테고리 풀 크기)`, 그로부터 6개 카테고리 순환 선택. 결정적이고 같은 날짜면 모든 사용자에게 같은 결과.
2. **카테고리별 대표 ETF 선정**: 각 카테고리 조건(asset_path / themes / 상품명 LIKE)에 매칭되는 ETF 중 **순자산총액 1위**(결측·상장폐지 제외, MVP-L01 규칙 재사용)를 뽑는다.

둘 다 비즈니스 로직이고 BE가 자연스러운 자리다. FE가 들고 가면 카테고리 조건·순환 규칙·결측 처리 규칙이 FE 상수로 누수된다.

## 결정

**홈 캐러셀 전용 엔드포인트 `GET /api/v1/home/etf-index`를 신설한다.**

- 요청 파라미터 없음. 서버가 오늘 날짜(KST, Clock bean 주입)로 세트를 계산한다.
- 응답(초안): `{"baseDate": "YYYY-MM-DD", "items": [{"category": "...", "ticker": "...", "name": "...", "assetClass": "...", "region": "...", "iconKey": "..."}]}`. 정확한 DTO는 구현 이슈에서 확정.
- INDEX 카테고리 정의는 BE 상수(Java enum 또는 yaml). [ADR 0033](0033-index-category-separate-from-themes.md).
- OpenAPI 명세는 springdoc 자동 생성(ADR 0010 code-first). FE는 `openapi-typescript`가 `schema.d.ts`에 타입 반영.
- FE는 TanStack Query 키 `['home-index', today]`로 캐시(ADR 0015). 날짜가 바뀌면 자연히 새 키.

## 검토한 선택지

| 선택지 | 장점 | 단점 |
| --- | --- | --- |
| **(2) 전용 BE API 신설 (채택)** | 기존 API에 영향 0. 테이블은 READ만. BE 테스트 결정적(Clock 주입). FE Vue Query 캐시 키 하나로 심플. code-first API spec(0010)와 정합 | 새 컨트롤러·Mapper·DTO·Mapper XML·테스트 신설. Day-of-year 계산이 BE 타임존 설정에 의존(KST 명시 필요) |
| (1) FE 전용 + 기존 `/etfs` 목록 API 재사용 | BE 신규 코드 0 | MVP-L01 일반 목록 API가 아직 미구현 → 선행 의존성. 카테고리 조건·결측 처리가 FE로 누수. FE가 카테고리마다 1번씩 호출(최대 8번) |
| (3) 하이브리드: BE는 ticker 배열, FE가 상세 재조회 | BE 쪽 로직 가벼움 | N+1 호출 패턴. 어떤 기존 패턴과도 맞지 않음. 테스트 2단계 |

## 결과

- 신규 패키지(예: `com.ssafy.etf.home`) 또는 기존 `etf` 패키지 안에 `HomeEtfIndexController`, `HomeEtfIndexService`, `HomeEtfIndexMapper`, Mapper XML, 응답 DTO를 신설한다. 정확한 패키지 구조는 구현 이슈에서 결정.
- Clock bean 주입 패턴은 PR #48 `InterestEtfService`가 이미 쓰고 있다. 그대로 재사용한다. 테스트에서 Clock·ZoneId 고정.
- 애플리케이션 전역 타임존은 KST(`Asia/Seoul`) 기준으로 명시한다 — 이미 다른 배치(종가 스냅샷 등)와 같은 전제라 추가 설정은 거의 없을 것. 구현 이슈에서 확인.
- 카테고리 조건의 상품명 LIKE 매칭은 KRX 원본 상품명 변경에 취약하다. 매칭 실패(카테고리의 ETF 0개) 시 MVP-H02의 "오늘은 대표 ETF가 없습니다" fallback으로 흡수한다.
- `docs/data/index-categories.md` 신설은 MVP-H02 구현 이슈 PR에서 함께 처리한다.

## 다시 검토할 조건

- INDEX 카테고리 수가 20개를 넘어 enum·yaml 관리가 번거로워질 때 → DB 테이블로 전환 검토
- 동일 날짜 세트를 캐시 레이어(Redis 등)로 끌어올려야 할 트래픽이 생길 때
- 카테고리별 대표 ETF 선정을 운영이 수동 오버라이드해야 할 요구가 생길 때 → 수동 큐레이션 레이어 추가 검토

## 변경 이력

- 2026-12-08: 작성
