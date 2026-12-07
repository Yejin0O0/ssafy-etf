# ETF 시작 가이드 문서 미결 목록

문서에 남은 일과 정하지 않은 것을 한곳에서 관리한다.

- 미결 목록은 이 문서 [2절](#2-미결-목록)에서만 관리한다. 레포 문서의 '미정'·'확인 필요'는 2절 번호로 링크한다.
- 정해지면 해당 문서를 고치고 2절에서 지운다. 1절 순서도 함께 고친다.
- 완료한 일의 기록은 남기지 않는다. 결정은 각 원본 문서(requirements·design·conventions)와 ADR 변경 이력에 있다.
- 문서 검토 이력: 1·2차 검토(2026-12-05~06)의 기록은 Git 커밋 `181f7af`의 이 파일 4~7절에, 3차 검토(2026-12-07)의 남은 항목은 2절 A18~A28·C14에 있다. 2026-12-07에 완료 기록을 지우고 남은 일만 두었다.

---

## 1. 남은 일 (우선순위)

| 순서 | 할 일 | 언제 | 근거 |
|---|---|---|---|
| 1 | 종가 미갱신 결정(2026-12-07: 그 ETF의 시세만 빠지면 마지막 실제 종가와 날짜를 배지와 함께 표시, 위험 수준은 주간 구간 안의 실제 종가로 계산)을 팀에 공유한다. 같은 날 팀 결정으로 기록한 '해당일 시세 결측 처리'를 바꾼 것이다 | 다음 팀 회의 | [data-pipeline.md](docs/design/data-pipeline.md) 검증 규칙 |
| 2 | 초안에만 있는 규칙을 문서로 옮긴다(목록 행 구성, 이메일 인증 증표, 카카오 연결 끊기 알림) | 해당 초안을 이슈로 올리기 전 | 2-1 A19·A24·A25 |
| 3 | 핵심 테이블의 키·유니크·삭제 동작·보관 기간을 정한다 | 첫 Flyway 마이그레이션 전 | 2-1 A16 |
| 4 | 화면·라우트·권한·로그인 복귀 대응표를 만든다 | 수직 기능 구현 전 | 2-1 A17 |
| 5 | 8유형 콘텐츠와 축별 근거 문장을 채우고, 문항 버전이 바뀐 제출과 공유 URL 입력의 규칙을 정한다(테스트 담당, 3·4와 함께 진행) | 결과 화면·공유 구현 전 | 2-1 A15·A20·A21 |
| 6 | 커뮤니티의 FE·BE 도메인 구조와 삭제된 글에 대한 쓰기 규칙을 정한다 | 커뮤니티 구현 전 | 2-1 A22·A23 |
| 7 | Spotless 포매터의 Java 25 처리를 실행으로 확인하고, FE·BE CI 워크플로를 만들어 문서와 대조한다 | FE·BE 프로젝트 생성 때 | 2-1 A14·A18 |
| 8 | 수동 배치 실행 주체, 상장일을 모르는 ETF의 판정, 가격 단위 조정 근거를 정한다 | 데이터 수집·위험 계산 구현 전 | 2-1 A27·A28, 2-2 C14 |
| 9 | 실제 호출로 확인한다. C10 → C11 → C12 → C13 → C8 → C9 → C7 순서로 보고, C1·C3~C6은 낮다 | 데이터 수집 구현 때 | 2-2 |
| 10 | DB 복원 후 인증 상태를 확인하는 조건을 시연 준비에 적는다 | 시연 준비 전 | 2-1 A26 |
| 11 | 남은 A~C 항목을 GitHub Issue(`needs-info`)로 올리고 문서 표시를 `#N` 링크로 바꾼다 | 검토를 마칠 때 | 2절 머리말 |
| 나중 | 2-3의 작은 것(통합 테스트 스크립트, 사용자 검증 지표, 약관, 인수 사례, 시연 준비), 2-4 Next 항목 | 각 항목의 시점, Next 시작 때 | 2-3, 2-4 |

2026-12-07: 2차 검토 정리 커밋 `6eb3a88`을 ADR 기준선으로 적었다([adr/README.md](docs/adr/README.md)). 이제 Accepted ADR의 결정은 새 ADR로만 바꾼다.

---

## 2. 미결 목록

2026-12-06부터 이 절이 하나뿐인 미결 목록이다(`.scratch/open-questions.md`를 합치고 지움).

- 정해지면 '위치'의 문서를 고치고 이 목록에서 지운다. 실제 데이터로 확인할 것은 2-2에 다음 번호(C10부터)로 올린다.
- 담당이 '팀'인 항목은 팀에서 정한다.
- 검토를 마치면 남은 A~C 항목을 GitHub Issue(`needs-info`)로 올리고, 문서의 표시를 `#N` 링크로 바꾼다([issue-tracker.md](docs/agents/issue-tracker.md)).

### 2-1. MVP 구현 전에 정해야 하는 것

| # | 질문 | 관련 | 위치 | 담당 | 언제까지 |
|---|---|---|---|---|---|
| A14 | BE 품질 도구 구성은 정했다(2026-12-04). 남은 것: Spotless Eclipse 포매터가 Java 25 새 문법을 처리하는지 실제 실행으로 확인 | 공통 | [backend.md](docs/conventions/backend.md) 2절 "도입할 때 확인할 것" | BE | BE 프로젝트 생성 때 |
| A15 | 8유형 이름·한마디·설명·이미지와 축별 근거 문장 6개. 문항 11개·선택지 ID·거부권·표시 순서·문항 버전 1은 채웠다. 채점·결과 화면·공유 OG·응답 로그(T10)·회원 결과(T12)가 모두 이 원본을 읽는다 | MVP-T05·T07·T09 | [risk-profile-content.md](docs/design/risk-profile-content.md) '미정' 칸 | 테스트 담당 | 결과 화면 구현 전 |
| A16 | 핵심 테이블의 키·유니크·삭제 동작·보관 기간: 회원 결과·비회원 임시 결과·이전 성공 기록, 응답·이벤트 로그, 관심 ETF·평가(`(회원, 종목)` 유니크), 이메일 인증·로그인 잠금·재설정 링크, 커뮤니티 게시글·댓글(초안은 erd.md 커뮤니티 테이블), 약관 동의 버전을 저장할지. Flyway 첫 마이그레이션이 원본이 되고, 탈퇴·결과 이전 로직이 이 관계(CASCADE·SET NULL, 임시 결과 24시간, 로그 보관)에 기대므로 먼저 정한다. 배치 테이블은 수집 구현 때 추가해도 된다 | MVP-A01·A02·A04·A06·T10·T11·T12·W01·D08·C03·C07 | [erd.md](docs/design/erd.md) | 팀 | 첫 Flyway 마이그레이션 전 |
| A17 | 화면·라우트·권한·로그인 복귀 대응표: 화면마다 URL 소유(FE/BE), 권한(공개·선택·필수·시스템), 로그인 후 복귀 위치·이어갈 동작, 요구사항 ID. 대상: 홈/목록, 상세, 관심 목록, 내 정보, 커뮤니티, 테스트·결과·공유(`/share/{code}` BE, `/test/shared/{code}` FE), 카카오 콜백, 재설정 링크. FE 라우터, BE 보안 설정, Vite 프록시 대상(`/api`, `/share`)이 이 표에서 나온다. 지금은 API 규약 9절, A03, T09, ADR 0017에 흩어져 있다 | MVP-A03·D01·T09·W03·C01~C03·C07 등 | 새 문서(`docs/design/`) | 팀 | 수직 기능 구현 전 |
| A18 | FE·BE CI 워크플로 작성과 문서 대조: 실행 명령, 변경 경로별 실행 조건, 이미지 생성 단계, PR 검사 기준이 [FE 규약](docs/conventions/frontend.md) 2절·[BE 규약](docs/conventions/backend.md)·[ADR 0007](docs/adr/0007-single-server-docker-compose.md)과 맞는지 확인하고, 동작 중인 검사와 도입 예정 검사를 문서에서 구분할지 정한다 | 공통 | [워크플로 목록](.github/workflows/) | FE·BE | FE·BE 프로젝트 생성 때 |
| A19 | 일반 목록의 행 구성 원본: 행 필드·표시 단위·행 클릭 동작을 L01에 적고 검색·관심 목록이 참조하게 한다. 상장폐지 행, 상단 날짜와 다른 행(종가 미갱신)도 적는다. 지금은 초안에만 있다 | MVP-L01·S02·W03 | [etf-list.md](docs/requirements/etf-list.md) L01, [목록 행 초안](.scratch/etf-list/issues/05-list-row-display.md) | 팀 | 목록 행 초안을 이슈로 올리기 전 |
| A20 | 진행 중 문항 버전이 바뀌었을 때의 제출 규칙: 채점 버전, 그 버전의 11문항·선택지 검증, 지원을 끝낸 버전의 재시작 안내. 문항 중복·빠진 응답·다른 문항의 선택지·지원하는 구버전 제출 사례 | MVP-T02~T04 | [risk-profile.md](docs/requirements/risk-profile.md), [테스트 콘텐츠](docs/design/risk-profile-content.md#5-문항-버전) | 테스트 담당 | 테스트 제출 구현 전 |
| A21 | 공유 URL `period`·`topic`·`ref`의 직렬화와 빠지거나 알 수 없는 값의 처리: 태그·이동·집계 결과, '상관없음'·한글·`AI·기술` 왕복 보존, 새 창에서도 같은 유형 | MVP-T08~T11 | [risk-profile.md](docs/requirements/risk-profile.md), [테스트 콘텐츠](docs/design/risk-profile-content.md) | 테스트 담당 | 공유 구현 전 |
| A22 | 커뮤니티의 FE·BE 도메인: 구조표에 폴더·패키지와 C01~C10 책임을 넣고 ETF 상장 상태·회원 현재 유형을 어디서 읽는지 적는다. 같은 작성자가 여러 번 나와도 목록·상세가 같은 캐릭터·태그 상태여야 한다 | MVP-C01~C10 | [backend.md](docs/conventions/backend.md)·[frontend.md](docs/conventions/frontend.md) 구조표 | FE·BE | 커뮤니티 구현 전 |
| A23 | 삭제된 글을 열어 둔 사용자의 쓰기: 부모 글 삭제 전후 댓글 작성·수정·삭제의 허용과 응답. 요청 순서와 관계없이 삭제한 글의 댓글이 다시 보이지 않고 댓글 수가 맞아야 한다 | MVP-C05~C09 | [community.md](docs/requirements/community.md), [erd.md](docs/design/erd.md) | 팀 | 커뮤니티 댓글 구현 전 |
| A24 | 이메일 인증 성공에서 가입까지의 증표: 증표 이메일과 가입 이메일의 결합, 소비 시점, 가입 실패 후 재사용 범위. 6자리 코드 10분과 증표 30분(초안의 안, 채택 여부 표시)을 구별한다. 지금은 초안에만 있다 | MVP-A01 | [auth.md](docs/design/auth.md), [인증 코드 초안](.scratch/auth/issues/02-email-verification-code.md) | 팀 | 인증 코드 초안을 이슈로 올리기 전 |
| A25 | 카카오 연결 끊기 알림을 탈퇴 처리하기 전의 조건: 발신 검증, 중복 알림, 없는 회원, 카카오 재호출 생략을 A06 흐름으로 옮긴다. 처리된 알림은 추가 삭제·외부 호출이 없고 검증 실패는 계정 상태를 바꾸지 않는다. 지금은 초안에만 있다 | MVP-A06 | [auth.md](docs/design/auth.md) A06 흐름, [연결 끊기 초안](.scratch/auth/issues/12-kakao-unlink-callback.md) | 팀 | 연결 끊기 초안을 이슈로 올리기 전 |
| A26 | DB 덤프를 복원했을 때 덤프 이후의 탈퇴·로그아웃이 되살아나지 않게 하는 조건: 덤프 사용 범위, 복원 뒤 인증·회원 데이터를 열기 전 확인할 것. 예비 노트북으로 바꿔도 종료한 세션·삭제한 계정으로 인증되지 않아야 한다 | MVP-A02·A06 | [ADR 0007](docs/adr/0007-single-server-docker-compose.md), [auth.md](docs/design/auth.md) | 팀 | 시연 준비 전 |
| A27 | 수동 배치 실행·상태 조회를 허용하는 주체와 검사 위치. 일반 회원 요청은 실행을 시작하지 않고, 담당자의 두 번째 요청은 기존 실행 상태를 받는다 | 공통 | [data-pipeline.md](docs/design/data-pipeline.md) 실행 방식, [auth.md](docs/design/auth.md) 역할 | BE | 수동 실행 API 구현 전 |
| A28 | 상장일을 모르는 ETF의 짧은 시세 이력 판정: 156주가 모두 있는 경우와 일부만 있는 경우의 처리, 다른 근거로 신규 상장을 확인할 수 있는 조건(신규 상장이면 자산 분류 대체, 이력 누락이면 미확인) | MVP-D05·L06 | [risk-level.md](docs/design/risk-level.md) 1-1·1-4, [field-mapping.md](docs/data/field-mapping.md) 상장일 | BE | 위험 수준 계산 구현 전 |

### 2-2. 데이터 수집을 구현할 때 확인할 것

실제 호출로 확인하면 된다. 수집 배치 이슈의 수용 기준에 넣어도 된다.

| # | 확인할 것 | 위치 |
|---|---|---|
| C1 | ⚠ 표시 필드: KRX 투자자별 이름 없는 키, 한투 순매수 거래대금 단위, 공공데이터포털 시세 필드, SEC 티커 속성 유무, 해외 운용사 파일의 머리글 줄 수 | [fields.md](docs/data/fields.md) |
| C3 | FMP 무료 플랜이 미국 ETF 구성·분배금까지 주는지, 저장·표시 조건 | [sources.md](docs/data/sources.md) |
| C4 | 공공데이터포털 '실시간' 표기와 실제 지연(다음 영업일 13시 이후)의 차이 | [sources.md](docs/data/sources.md) 출처별 갱신 |
| C5 | 한국투자증권 Open API의 ETF 실수신, 지연, 인증·표시 권한 | [sources.md](docs/data/sources.md) 출처별 갱신 |
| C6 | SEC N-PORT 월별 공개의 적용 시점 | [sources.md](docs/data/sources.md) 출처별 갱신 |
| C7 | 환헤지 상품명 표기가 `(H)`·`(합성 H)` 말고 더 있는지(전체 상품명으로 확인) | [classification.md](docs/data/classification.md) `currency_hedged` |
| C8 | ETFro 상장폐지 목록(HTML 표)에서 종목코드와 폐지일을 안정적으로 연결하는 방법, 이용 조건 | [field-mapping.md](docs/data/field-mapping.md) 상장폐지일 |
| C9 | 이미 상장폐지된 ETF의 기초지수명·구성종목명을 ETFro·KRX에서 구할 수 있는지(없으면 그 ETF는 임베딩 '생성 불가'로 관심 기반 계산에서 빠진다) | [etf-list.md](docs/requirements/etf-list.md) MVP-L09, [data-pipeline.md](docs/design/data-pipeline.md) 임베딩 누락 |
| C10 | ETFro 종목별 JSON(`/etf/{코드}.json`)의 호출 제한(내부 API는 IP당 분당 10회 기록. 같으면 1,191종목 수집에 약 2시간) | [data-pipeline.md](docs/design/data-pipeline.md) 남은 확인·결정 |
| C11 | 08:30에 KRX T일 데이터가 들어오는지 | [data-pipeline.md](docs/design/data-pipeline.md) 남은 확인·결정 |
| C12 | ETFro `as_of`가 08:30에 T인지, 구성·분배처럼 늦게 갱신되는 항목이 있는지(있으면 `as_of` 검증 잠정 규칙을 고친다) | [data-pipeline.md](docs/design/data-pipeline.md) 남은 확인·결정 |
| C13 | KRX 휴장일 자료를 초기 적재 시작일(T₀ − 1,106일)부터 구할 수 있는지(초기 적재의 거래일 계산) | [data-pipeline.md](docs/design/data-pipeline.md) 남은 확인·결정 |
| C14 | 가격 단위 조정(분할·병합 등)을 확인하고 해제하는 근거: 확인 근거·대상 종목·효력일·비교 가능한 시세 구간·재계산 조건. 조정 확인, 단순 급등락, 해제 세 사례를 구별하고, 실제로 확보할 수 있는 근거는 수집 담당이 확인한 뒤 채택한다 | [field-mapping.md](docs/data/field-mapping.md) 확인되지 않은 Key, [risk-level.md](docs/design/risk-level.md) 1-1·4-5 |
| C15 | 구성종목의 현금·파생 행을 규칙대로 구분할 수 있는지 실제 응답으로 확인(상위 구성 표시·임베딩 입력에서 뺀다) | [field-mapping.md](docs/data/field-mapping.md) 구성종목, [etf-detail.md](docs/requirements/etf-detail.md) D03 |

### 2-3. 작은 것

| # | 질문 | 위치 |
|---|---|---|
| D2 | FE·BE 통합 테스트 실행 스크립트 | [README.md](README.md) 실행과 테스트 |
| D3 | 사용자 검증의 관찰 과업·표본·목표치·일정(지표 식은 T11에 있다). 사용자 검증 전에 정한다 | [overview.md](docs/product/overview.md), [risk-profile.md](docs/requirements/risk-profile.md) T11 |
| D4 | 약관 문구와 버전. 가입 화면 구현 때 정한다(동의 버전 저장 여부는 A16) | [auth.md](docs/requirements/auth.md) A01 |
| D5 | 요구사항별 인수 사례와 가짜 데이터. 첫 통합 때 만든다 | [requirements/](docs/requirements/README.md) |
| D6 | 시연 준비: 두 노트북을 최신 코드·DB 덤프로 맞추고 발표 전날 데이터를 최신으로 만든다. 이용 범위(지정된 인원 시연)와 GMS 전송 전제를 시연 전에 다시 확인한다(DB 복원 뒤 인증 상태는 A26) | [ADR 0007](docs/adr/0007-single-server-docker-compose.md), [sources.md](docs/data/sources.md) 이용 범위 |

### 2-4. Next라서 지금 정하지 않는 것

MVP 범위 밖이다. 해당 기능을 MVP로 당기거나 Next를 시작할 때 다시 본다.

| 질문 | 관련 | 위치 |
|---|---|---|
| 계정 연결 시 관심 ETF·성향 결과·평가 병합 규칙 | MVP-A08 | [auth.md](docs/requirements/auth.md) A08 |
| 비슷한 ETF의 겹침 기준 | MVP-D10 | [etf-detail.md](docs/requirements/etf-detail.md) D10 |
| 괴리율 경고 배지 기준값 | MVP-D12 | [etf-detail.md](docs/requirements/etf-detail.md) D12 |
| 가격 차트 기간 선택 옵션 | MVP-D13 | [etf-detail.md](docs/requirements/etf-detail.md) D13 |
| ETFro 추적오차 값의 정의(거래소 값과 같은지, 일별인지 기간인지) | MVP-D14 | [etf-detail.md](docs/requirements/etf-detail.md) D14 |
| 자연어 검색 상세 | MVP-L10 | [etf-list.md](docs/requirements/etf-list.md) L10 |
| 해외 상장 ETF의 데이터 출처(시세·수익률·비용·분배금). 미국 외 시장은 별도 조사 | 범위 밖 | [sources.md](docs/data/sources.md) 출처 표 |
| AI(LLM) 모델·호출 위치, 동기 호출 vs 미리 생성, 타임아웃·대체 문구 조건, 생성 결과 검토 기준 | MVP-L07·L10 | [architecture.md](docs/design/architecture.md) 기술 스택 AI(LLM), [sources.md](docs/data/sources.md) |
