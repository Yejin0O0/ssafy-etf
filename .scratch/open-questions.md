# 아직 정하지 않은 것

문서 곳곳에 "확인 필요", "미정", "결정 필요", ⚠로 남아 있는 항목을 한곳에 모았다. (2026-12-03 기준)

- 정해지면 "위치"의 문서를 고치고 이 목록에서 지운다.
- 레포를 만든 뒤에는 A~C 항목을 GitHub Issue(`needs-info`)로 올리고, 문서의 표시를 `#N` 링크로 바꾼다.
- 담당이 비어 있는 항목은 팀에서 정한다.

## A. MVP 구현 전에 정해야 하는 것

해당 기능을 만들기 시작하기 전에 답이 있어야 한다. 정하지 않고 시작하면 구현자가 값을 추측해 넣게 된다.

| # | 질문 | 관련 | 위치 | 담당 | 언제까지 |
|---|---|---|---|---|---|
| A2 | 위험 한도(`riskLimit`) 값과 계산식. 유형 한도와 기간 한도 중 더 안전한 쪽을 쓰기로 했고, 한도값은 미정 | MVP-T04, MVP-L06 | [risk-profile.md](../docs/requirements/risk-profile.md) T04 | 투자성향 테스트 | T04·추천 카드 시작 전 |
| A14 | BE 품질 도구 구성은 정했다(2026-12-04). 남은 것: Spotless Eclipse 포매터가 Java 25 새 문법을 처리하는지 실제 실행으로 확인 | 공통 | [backend.md](../docs/conventions/backend.md) 2절 "도입할 때 확인할 것" | BE | BE 프로젝트 생성 때 |

## B. 시연 전에 정해야 하는 것 (배포·운영)

남은 것이 없다. (2026-12-04)

- 배포 위치는 시연 노트북으로 정했다([ADR 0007](../docs/adr/0007-single-server-docker-compose.md)). 서버 사양·도메인·접근 제한·HTTPS·CD·배포 승인과 태그는 서버로 옮기기로 할 때 정한다. 옮길 조건은 ADR 0007 "다시 검토할 조건"에 있다.
- 데이터 허용 범위는 이미 답을 받았다. 팀원과 평가자 등 지정된 인원에게 시연하는 것은 허용된다([sources.md](../docs/data/sources.md) 이용 범위). 노트북 시연은 이 범위 안이다.
- 시연 준비(두 노트북을 최신 코드·DB 덤프로 맞추고, 발표 전날 켜서 데이터를 최신으로)는 ADR 0007에 적었다.

## C. 데이터 수집을 구현할 때 확인할 것

실제 호출로 확인하면 되는 것들이다. 수집 배치 이슈의 수용 기준에 넣어도 된다.

| # | 확인할 것 | 위치 |
|---|---|---|
| C1 | ⚠ 표시 필드: KRX 투자자별 이름 없는 키, 한투 순매수 거래대금 단위, 공공데이터포털 시세 필드, SEC 티커 속성 유무, 해외 운용사 파일의 머리글 줄 수 | [fields.md](../docs/data/fields.md) |
| C2 | 국내 ETF 분배금 이력의 출처 (KRX에 있는지) | [sources.md](../docs/data/sources.md) 먼저 확인할 것 |
| C3 | FMP 무료 플랜이 미국 ETF 구성·분배금까지 주는지, 저장·표시 조건 | [sources.md](../docs/data/sources.md) |
| C4 | 공공데이터포털 '실시간' 표기와 실제 지연(다음 영업일 13시 이후)의 차이 | [sources.md](../docs/data/sources.md) 출처별 갱신 |
| C5 | 한국투자증권 Open API의 ETF 실수신, 지연, 인증·표시 권한 | [sources.md](../docs/data/sources.md) 출처별 갱신 |
| C6 | SEC N-PORT 월별 공개의 적용 시점 | [sources.md](../docs/data/sources.md) 출처별 갱신 |

sources.md "먼저 확인할 것"의 ETFro 이용 조건 항목은 이미 답을 받았다(비공개 시연만 가능). 그 메모는 정리할 때 지운다.

## D. 작은 것

| # | 질문 | 위치 |
|---|---|---|
| D2 | FE·BE 통합 테스트 실행 스크립트 | [README.md](../README.md) 실행과 테스트 |
| D3 | 사용자 검증의 표본·목표치·일정 | [overview.md](../docs/product/overview.md) |

## E. Next라서 지금 정하지 않는 것

MVP 범위 밖이다. 해당 기능을 MVP로 당기거나 Next를 시작할 때 다시 본다.

| 질문 | 관련 | 위치 |
|---|---|---|
| 계정 연결 시 관심 ETF·성향 결과·평가 병합 규칙 | MVP-A08 | [auth.md](../docs/requirements/auth.md) A08 |
| 비슷한 ETF의 겹침 기준 | MVP-D10 | [etf-detail.md](../docs/requirements/etf-detail.md) D10 |
| 괴리율 경고 배지 기준값 | MVP-D12 | [etf-detail.md](../docs/requirements/etf-detail.md) D12 |
| 가격 차트 기간 선택 옵션 | MVP-D13 | [etf-detail.md](../docs/requirements/etf-detail.md) D13 |
| ETFro 추적오차 값의 정의(거래소 값과 같은지, 일별인지 기간인지) | MVP-D14 | [etf-detail.md](../docs/requirements/etf-detail.md) D14 |
| 자연어 검색 상세 | MVP-L10 | [etf-list.md](../docs/requirements/etf-list.md) L10 |
| 관심 ETF 페이지 진입점, 비회원에게 보일지 | MVP-W04 | [interest-etf.md](../docs/requirements/interest-etf.md) W04 |
| 해외 상장 ETF의 데이터 출처(시세·수익률·비용·분배금). 미국 외 시장은 별도 조사 | 범위 밖 | [sources.md](../docs/data/sources.md) 출처 표 |
| LLM 동기 호출 vs 미리 생성, 타임아웃·대체 문구 조건, 생성 결과 검토 기준 | MVP-L07 | [architecture.md](../docs/design/architecture.md) 결정 필요, [sources.md](../docs/data/sources.md) |
