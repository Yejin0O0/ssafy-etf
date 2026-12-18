# 디자인 시스템

화면을 만들 때 고르는 색·글자·모양과 공통 UI 규칙을 정한다.

- 목업(「ETF 탐색 홈 · 미니멀」 아티팩트)과 이 문서가 다르면 이 문서가 기준이다. 목업은 화면 배치를 볼 때만 참고한다.
- 토큰 원본은 `frontend/src/shared/styles/theme.css`다. 아래 [토큰 파일](#토큰-파일) 블록은 그 사본이고, 둘이 다르면 `npm run test:unit`이 실패한다.
- 화면으로 보려면 [Storybook](#storybook)을 연다. 스타일 작성 방식은 [ADR 0025](../adr/0025-tailwind-css-v4.md), Storybook 도입은 [ADR 0026](../adr/0026-storybook-ui-catalog.md)을 따른다.

## 원칙

- 흰 바탕, 잉크 남색 글자, 블루 포인트, 둥근 모서리로 차분하게 만든다. 세계관 장식(캐릭터, 콜라주)은 투자 스타일 화면과 빈 상태에만 쓰고, ETF 정보 화면에서는 숫자와 설명이 먼저 보이게 한다.
- 근거: 디자인 레퍼런스 검토에서 진한 시안은 "ETF와 이질감, 너무 쎄다"는 평가를 받았다.
- 블루는 링크·선택됨·진행·포커스를 뜻한다. 버튼 바탕에 쓰지 않는다.

## 토큰

클래스는 Tailwind 형식으로 쓴다. 예: `text-ink`, `bg-surface`, `border-line`, `text-15`, `rounded-2xl`, `shadow-hover`, `desktop:text-18`.

### 색

| 토큰 | 값 | 쓰는 곳 |
| --- | --- | --- |
| `ink` | `#0e1638` | 제목, 강한 글자, 주 버튼 바탕 |
| `ink-body` | `#26305c` | 본문 |
| `ink-label` | `#3a4778` | 입력 라벨, 표 머리, 메뉴 |
| `ink-sub` | `#4b5a95` | 보조 설명 |
| `ink-mute` | `#5e6ca1` | 기준일, 출처, 메타 정보 |
| `ink-faint` | `#9aa3c4` | placeholder, 비활성. 읽어야 하는 글자에는 쓰지 않는다 |
| `line` | `#dde4f6` | 카드·입력칸 테두리 |
| `line-soft` | `#eef1f9` | 목록 행 구분선 |
| `line-strong` | `#c9d3ef` | 점선 박스, 강조 테두리 |
| `page` | `#f5f8ff` | 정보 화면 바탕(둘러보기·상세·커뮤니티) |
| `surface` | `#ffffff` | 카드, 흰 바탕 화면(테스트·결과·로그인) |
| `sunken` | `#f1f4fc` | 입력칸 바탕, 보조 박스 |
| `brand` | `#2433d6` | 링크, 선택된 칩·탭, 강조 숫자 |
| `brand-hover` | `#1d29b8` | 링크 hover |
| `focus` | `#2f6bff` | 포커스 테두리, 진행 표시, 단계 표시 |
| `brand-soft` | `#eaf0ff` | 선택된 항목 바탕, 안내 띠 |
| `brand-line` | `#a9bfff` | 선택된 항목 테두리, hover 테두리 |
| `card` · `card-deep` | `#14214f` · `#0b1434` | 네이비 ETF 카드(그라데이션은 `card`→`card-deep`) |
| `card-sub` | `#9fb6ff` | 네이비 카드 위 보조 글자 |
| `accent` | `#ff7a1a` | 테스트 진행선, "챙겨볼 점" 표시, 헤더 네비의 투자 스타일 테스트 강조 점. 흰 바탕 글자 대비가 약 2.6:1이라 글자 색으로 쓰지 않는다 |
| `caution` · `caution-soft` · `caution-line` | `#c2410c` · `#fff4ec` · `#ffd6bd` | 주의 글자·바탕·테두리, 레버리지·인버스 배지, 삭제 |
| `up` | `#e03229` | 상승 |
| `down` | `#0e6fb3` | 하락 |
| `risk-1` ~ `risk-6` · `risk-empty` | `#b8390a` ~ `#fcc9a5` · `#e6e9f2` | 위험 수준 게이지. 1단계가 가장 진하다 |
| `like` | `#ff5a5f` | 관심 ETF 하트 |
| `kakao` | `#fee500` | 카카오 로그인 버튼(카카오 가이드 색이라 바꾸지 않는다) |
| `tape-peach` · `tape-lime` · `tape-violet` | `#ffc9a3` · `#dcee6b` · `#c9b2f6` | 투자 스타일 결과·공유 화면 콜라주 장식 |
| `white` | `#ffffff` | 진한 바탕 위 글자 |

- `ink`~`ink-mute`는 `surface`·`page`·`sunken` 위에서 대비 4.5:1 이상이다. 흰 글자는 `ink`·`brand`·`card` 위에서 4.5:1 이상이다.
- `down`은 `brand`와 눈으로 구분되게 하늘색 쪽으로 골랐다(CIEDE2000 색 차이 20.9). 목업의 하락색 `#1c5fe0`은 쓰지 않는다.

### 글자

- 글꼴: `font-sans`(Pretendard), `font-mono`(JetBrains Mono — 숫자, 종목코드, 페이지 번호).
- 크기는 px 숫자로 부른다: `text-12` `text-13` `text-14` `text-15` `text-16` `text-18` `text-20` `text-24` `text-30` `text-44`.

| 쓰는 곳 | 크기 | 굵기 | 자간 |
| --- | --- | --- | --- |
| 화면 제목 | `text-30` (모바일 `text-24`) | `font-black` | `tracking-tighter` |
| 섹션 제목 | `text-20` (모바일 `text-18`) | `font-extrabold` | `tracking-tighter` |
| 카드 제목 | `text-18` | `font-extrabold` | `tracking-tight` |
| 본문 | `text-15` | `font-normal` | — |
| 표·목록 | `text-14` | `font-semibold` | — |
| 메타·출처 | `text-12`, `text-13` | `font-normal` | — |
| 결과 유형 이름 등 큰 숫자·이름 | `text-44` | `font-extrabold` | `tracking-tighter` |

### 모양

| 토큰 | 값 | 쓰는 곳 |
| --- | --- | --- |
| `rounded-sm` | 6px | 배지 |
| `rounded-md` | 10px | 작은 버튼, 메뉴 항목 |
| `rounded-lg` | 12px | 입력칸, 버튼, 안내 박스 |
| `rounded-xl` | 16px | 정보 박스, 목록 표 |
| `rounded-2xl` | 20px | 카드 |
| `rounded-full` | — | 칩, 태그, 아바타 |
| `shadow-hover` | — | 카드 hover |
| `shadow-pop` | — | 드롭다운, 메뉴 |
| `shadow-hero` | — | 상세 화면 대표 카드 |

- 간격은 Tailwind 기본(4px 단위)을 그대로 쓴다. 카드 안쪽 여백은 `p-5`(모바일 `p-4`), 섹션 사이는 `mt-9`를 기본으로 한다.
- 움직임은 `ease-soft`와 `duration-200`·`duration-250`·`duration-400`만 쓴다. 기기에서 움직임 줄이기를 켜면 `motion-reduce:` 로 끈다.
- 반복 움직임은 엿보는 캐릭터에만 쓴다. `animate-peek-idle`(평소 가끔 들썩이기)·`animate-peek-wave`(손 흔들기)를 `motion-safe:`와 함께 쓴다.
- 투자 스타일 결과 화면의 등장 움직임은 `animate-result-paper`·`animate-result-art`·`animate-result-tape`·`animate-result-chip`을 `motion-safe:`와 함께 한 번만 쓴다. 목업의 튀어나오는 움직임이라 위 duration 규칙의 예외다.
- 화면 구간은 `desktop:` 하나다. 900px 이하가 모바일이고, 클래스는 모바일 기준으로 쓴 뒤 `desktop:`에서 바꾼다.

### 지워진 기본값

Tailwind 기본 색·글자 크기·모서리·화면 구간은 지웠다. `text-gray-500`, `bg-blue-500`, `text-base`, `rounded-3xl`, `md:`를 쓰면 **오류 없이 스타일이 빠진다.** 화면에서 색이나 크기가 안 먹으면 먼저 이 표에 있는 토큰인지 확인한다.

## 공통 UI

여러 도메인에서 쓰는 UI는 `frontend/src/shared/components/`의 `Base*` 컴포넌트로 만든다. 화면에서는 클래스를 새로 조합하기 전에 아래 컴포넌트가 있는지 먼저 본다. 상태별 모습은 [Storybook](#storybook)의 「공통」에서 본다.

| 컴포넌트 | 언제 쓰나 | 하지 말 것 |
| --- | --- | --- |
| `BaseButton` | 모든 버튼. `variant` primary·secondary·text·danger, `size` lg·md·sm. 버튼 모양의 내부 이동 링크는 `to`를 준다 | 주 버튼(primary)을 한 화면에 두 개 이상 두기, 버튼 바탕에 `brand` 쓰기 |
| `BaseChip` | `isSelected`가 없으면 정보 태그(자산 유형·테마), 있으면 선택 칩. 정렬처럼 하나만 고르면 `mode="single"`(잉크), 필터처럼 여러 개 켜면 `mode="multi"`(브랜드 옅은 바탕) | 누를 수 없는 태그에 hover 효과 넣기 |
| `BaseBadge` | 짧은 상태 표시. 기본(caution)은 레버리지·인버스 배지 | 위험 수준 대신 쓰기, "고위험" 같은 말 쓰기 |
| `BaseSectionTitle` | 정보 화면의 구역 제목. `aside` 슬롯에 출처·기준일 | 제목마다 다른 크기·색 쓰기 |
| `BaseCard` | `variant="white"`는 정보 묶음, `variant="etf"`는 ETF 대표 카드(추천 카드 머리, 상세 대표 카드, 결과 추천 후보). 눌러서 이동하면 `isInteractive` | 네이비 카드를 정보 표 대신 쓰기 |
| `BaseInput` | 라벨이 위에 있는 입력칸(`v-model`). 오류 문구는 `error`, 안내는 `hint` | placeholder로 라벨 대신하기 |
| `BaseChangeRate` | 등락률. 상승 `text-up`·▲·+, 하락 `text-down`·▼·−, 0은 `text-ink`. `baseDate`를 넘기면 "기준"을 붙인다 | 색만으로 상승·하락 알리기 |
| `BaseRiskGauge` | 위험 수준(MVP-D05). `variant="short"`(기본, 카드용)는 "변동 ■■■□□□ 보통" + ⓘ, `variant="full"`(상세용)은 "가격 변동 보통 · 서비스 산출 기준" + 설명 한 줄(`description`으로 산출 방식별 문장을 넘기고, 없으면 기본 설명), 시세 이력이 짧으면 `isFallback`으로 "대체 기준". 위험 수준이 없으면 `missingReason`이 `CHECKING`일 때 "가격 변동 정보 확인 중"(짧은 형은 "변동 확인 중"), 없으면 `-`와 "데이터 미확인" | 숫자로 단계 보여주기, 빨강·파랑·초록 쓰기, 부등호로 위험 한도 비교하기(`isWithinRiskLimit`만 쓴다) |
| `BaseSearchInput` | ETF 검색칸(MVP-S01). 서버가 준 후보를 최대 5개 드롭다운으로 보여주고, 고르면 `select`(상세 화면), Enter·"전체 보기"는 `submit`(검색 중 목록). "전체 보기"는 `hasMore`(결과 5개 초과)일 때만 보인다. 빈칸 Enter는 아무것도 보내지 않는다(검색 해제는 ✕). 조회할 검색어는 `term`으로 보내고 한글 조합 중에는 보내지 않는다. 조회 실패(`isError`)면 드롭다운을 닫는다. 레버리지·인버스는 `badge` | 화면마다 검색칸을 새로 만들기, 후보 순서를 FE에서 다시 정하기 |
| `BaseTabs` | 같은 자리의 내용을 바꾸는 알약 탭(`v-model`). ← → Home End 키로 옮기고, `idPrefix`로 패널과 잇는다 | 페이지 이동 메뉴나 스크롤로 구역을 찾아가는 메뉴로 쓰기(그건 링크다) |
| 토스트 (`useToast`) | 짧은 결과 알림. `App.vue`의 `BaseToastHost`가 그리고, 어디서든 `useToast().show(문구, { action })`. 행동이 있으면 6초, 없으면 4초. 마우스를 올리거나 포커스가 있는 동안에는 멈춘다 | 오류를 토스트로만 알리기(조회 실패는 `BaseErrorState`) |
| `BaseInfoTip` | 어려운 용어·비용 항목·위험 수준 옆 ⓘ 설명(MVP-D02·D04·D05). `label`은 무엇에 대한 설명인지(버튼 이름 "<label> 설명"). 모바일은 눌러서 고정 | 꼭 읽어야 하는 내용을 ⓘ 안에만 두기 |
| `BaseTooltip` | 짧은 보충 설명. 값이 없을 때의 "데이터 미확인" 안내. Esc로 닫는다 | 꼭 읽어야 하는 내용을 툴팁에만 두기 |
| `BaseSkeleton` | 조회 화면의 로딩 상태(`isPending`). `shape` text(줄 수 `lines`)·block·circle, block 높이는 부모가 `class="h-20"`처럼 정한다. 감싸는 영역에 `aria-busy="true"` | 로딩을 빙글 도는 표시나 빈 화면으로 두기 |
| `BaseHeartButton` | 찜 하트(`isPressed`, `@toggle`). ETF 상세 화면과 관심 ETF 페이지에서만 쓴다. 즉시 반영·실패 시 되돌리기·안내 문구는 도메인이 맡는다(MVP-W01) | 일반 목록·AI 추천 카드·검색 드롭다운에 하트 두기(용어집 "찜") |
| `AppHeader` | 전역 헤더 껍데기(MVP-H03·CMP-01). 로고 `ssafy ETF`(랜딩 `/`으로)와 고정 메뉴 4개(투자 스타일 테스트·ETF 둘러보기·ETF 비교·커뮤니티). 맨 앞 투자 스타일 테스트는 글자 앞 `accent` 점과 `font-bold`로 강조한다(버튼 모양 아님, 글자 색은 다른 메뉴와 같다). 활성 메뉴는 경로로 정해 `aria-current="page"`를 붙인다(`/etf/*`는 ETF 둘러보기, `/compare*`는 ETF 비교, 랜딩은 없음). 900px 이하에서는 검색칸과 메뉴가 아래 줄로 내려가고 메뉴는 같은 순서로 가로 스크롤한다. 데스크톱에서 한 줄이 모자라면 검색칸이 줄어들고(최대 `max-w-sm`) 메뉴 4개는 줄어들지 않는다. 검색칸은 `search` 슬롯, 계정 영역은 `account` 슬롯 | 페이지마다 헤더나 메뉴를 따로 만들기 |
| `AppLayout` | 페이지 틀. "본문으로 건너뛰기" + 전역 헤더 + 폭이 정해진 `main`. 헤더 검색칸은 `form[role=search]` 안의 ETF 검색창, 계정 영역은 비회원이면 로그인 버튼(`BaseButton` 보조, 지금 화면을 돌아갈 곳으로 담음), 회원이면 닉네임 메뉴(`AppAccountMenu`)로 채운다. 정보 화면은 `tone="page"`. 투자 스타일 테스트 문항 진행 화면만 자체 헤더(`RiskProfileQuestionScreen`)를 쓴다(MVP-H03 예외). 결과·공유 결과 화면은 전역 헤더를 쓴다 | 페이지마다 바깥 여백·최대 폭을 따로 정하기, 화면마다 메뉴·검색칸 넘기기 |
| `NotFoundPage` (`pages/`) | 없는 주소(라우터 맨 끝 `not-found`)만 맡는다. 캐릭터 + "페이지를 찾을 수 없어요" + 랜딩(`/`)으로. 없는 ETF는 etf 상세 화면이 "찾을 수 없는 ETF예요" 안내 후 목록으로 보낸다(MVP-D01) | 없는 ETF를 빈 상세 화면으로 보여주기 |
| `AppAccountMenu` | 로그인한 헤더의 닉네임 메뉴(`nickname`, `items`, `@logout`). 로그아웃 위 항목은 밖에서 넘긴다(지금은 "내 정보"·"관심 ETF", MVP-A05·W04) | 메뉴 안에서 로그아웃 API를 직접 부르기(auth 도메인이 `@logout`에서 한다) |
| `BaseCheckbox` | 라벨까지 눌리는 체크박스(`v-model`). 가입 약관 동의(`required`면 "(필수)")와 평가 전 "이 ETF를 보유해 봤어요" | 동의 문구를 체크박스 밖 다른 줄에 따로 쓰기 |
| `BaseDialog` | 확인 창(`v-model:is-open`, `title`, `description`, `actions` 슬롯). 포커스를 창 안에 가두고, Esc·바깥 클릭으로 닫고, 닫히면 연 버튼으로 포커스를 돌려준다 | 단순 알림을 창으로 띄우기(토스트를 쓴다), 창 안에 창 열기 |
| `LoginPromptDialog` | 로그인 유도 창(MVP-A03). 비회원이 찜·평가·결과 저장을 누르면 `reason`과 함께 띄운다. `@login`에서 auth가 로그인 화면으로 보내고 원래 화면으로 돌려보낸다. 취소하면 원래 화면 그대로 | 회원 기능을 누르자마자 로그인 화면으로 바로 보내기 |
| `BaseEmptyState` · `BaseErrorState` | 조회는 됐는데 데이터가 없을 때 · 조회가 실패했을 때(FE 컨벤션 7절의 네 가지 상태). 캐릭터 + 한 줄 제목 + 안내 + 보조 버튼 하나 | 서버 오류 메시지를 그대로 보여주기 |

### 숫자 표시 (`shared/format`)

- `formatPercent(0.1234)` → `12.34%`, `formatSignedPercent(-0.0045)` → `−0.45%`, `formatWon(10234.5)` → `10,235원`, `formatBaseDate('2026-12-04')` → `2026.12.04`.
- 큰 금액(순자산총액·거래대금)은 `formatLargeWon`으로 억 원·조 원을 쓴다: `formatLargeWon(123_400_000_000)` → `1,234억 원`, `formatLargeWon(5_230_000_000_000)` → `5.2조 원`.
- 옵션은 객체로 넘긴다. 자릿수는 `formatPercent(0.12345, { digits: 3 })` → `12.345%`, 날짜 모양은 `formatBaseDate('2026-12-04', { style: 'short' })` → `12월 4일`.
- 값이 `null`이면 기본으로 `MISSING`(`-`, 결측 사유 미확인)을 돌려준다. 화면에서는 `BaseTooltip`으로 `MISSING_HINT`("데이터 미확인")를 붙인다. 미공개처럼 사유가 다르면 `{ missing: '미공개' }`처럼 문구를 넘긴다. 0은 빈 값이 아니다. 규칙은 FE 규약 '빈 값·누락값 표시'를 따른다.
- 결측 사유별 표시(미공개·해당 없음·확인 중)를 그리는 공통 부품은 용어집에 결측 사유의 코드 이름이 정해지면 추가한다.
- 컴포넌트에서 `toFixed`, `toLocaleString`을 직접 쓰지 않는다(FE 컨벤션 7절).

### 위험 수준 게이지

- 용어집 「위험 수준」을 따른다. 1단계가 가장 위험하고, 칠한 칸 수는 `7 − 단계`다(4단계 = 변동 ■■■□□□ 보통).
- 라벨은 1~6단계 순서로 매우 큼 / 큼 / 다소 큼 / 보통 / 작음 / 매우 작음이다. 짧은 형은 "변동 ○○", 전체 형은 "가격 변동 ○○"로 쓴다(MVP-D05).
- 칠한 칸은 단계별 주황 진하기(`risk-1`이 가장 진함 ~ `risk-6`), 빈 칸은 `risk-empty`(회색)다.

### 아직 컴포넌트로 만들지 않은 것

아래는 규칙만 있다. 두 도메인 이상에서 쓰게 되면 `Base*`로 만든다.

- 목록 표: `bg-surface border border-line rounded-xl`, 행 구분 `border-line-soft`, 행 hover `bg-page`. 숫자 열은 오른쪽 정렬, `tabular-nums`. 열 구성이 도메인마다 달라서 지금은 각 도메인에서 만든다.
- 인라인 수정: 값 하나를 고칠 때는 화면·창을 따로 두지 않고 그 자리에서 고친다. 보기 상태는 값 옆에 `BaseButton variant="text" size="sm"` 수정 버튼을 둔다. 편집 상태는 `BaseInput`과 오른쪽 아래 취소(`text`)·저장(`primary`) `sm` 버튼이다. 입력창에 포커스를 옮기고, Esc는 취소다. 취소·저장 뒤에는 수정 버튼으로 포커스를 돌려준다. 지금은 닉네임 변경(MVP-A11, `NicknameEditor`)만 쓴다.

## 캐릭터

- 엿보는 캐릭터(`peek-line`, `peek-peek`, `peek-wave`): 빈 상태, 로딩, 화면의 주요 행동 강조에만 쓴다. 한 화면에 하나만 둔다.
- 투자 스타일 도감 01~08: 투자 스타일 테스트·결과·공유 화면과 커뮤니티 닉네임 아이콘에만 쓴다. ETF 정보 화면 본문에는 넣지 않는다.
- 캐릭터는 장식이다. 이미지에 `alt=""`와 `aria-hidden="true"`를 주고, 뜻이 필요한 내용은 글자로 따로 쓴다.

## 지킬 규칙

- 색·크기·모서리는 토큰 클래스만 쓴다. `bg-[#2433d6]`, `text-[13px]`, `rounded-[14px]` 같은 임의 값은 쓰지 않는다.
- 상승·하락은 색만으로 알리지 않는다.
- 리뷰어는 PR에서 아래 명령으로 임의 값을 찾는다. 결과가 있으면 토큰 클래스로 바꾸도록 요청한다.

```bash
rg '\[#[0-9a-fA-F]{3,8}\]|(text|rounded)-\[[0-9]' frontend/src
```

## Storybook

- `frontend/`에서 `npm run storybook`으로 연다(<http://localhost:6006>).
- 「기초/디자인 토큰」 페이지는 `theme.css`를 그대로 읽어 색·글자 크기·모서리·그림자를 보여준다.
- 「공통」 아래에 `shared/components`의 `Base*` 컴포넌트가 상태별로 있다.
- 공통 컴포넌트를 추가·변경하는 PR에는 같은 폴더의 `BaseXxx.stories.ts`를 함께 넣는다. 이 문서의 [공통 UI](#공통-ui) 규칙을 story 설명(`docs.description`)에 한두 줄로 옮긴다.
- 도메인(`features/*`) 컴포넌트의 story는 선택이다.

## 바꿀 때

- 토큰을 추가·변경하면 `frontend/src/shared/styles/theme.css`를 고치고, 아래 블록을 같은 내용으로 맞춘다. 같은 PR에서 고친다.
- `theme.spec.ts`가 문서 블록과 파일이 같은지, 글자 대비(4.5:1)와 하락·브랜드 색 차이가 지켜지는지 검사한다. 값을 바꿔 테스트가 실패하면 값을 다시 고른다.
- 글꼴은 npm 패키지 `pretendard`와 `@fontsource-variable/jetbrains-mono`로 불러온다(`src/assets/main.css`).

## 토큰 파일

```css
/* 디자인 토큰. 기준 문서: docs/design/design-system.md */
@theme {
  /* Tailwind 기본값을 지우고 아래 토큰만 쓴다 */
  --color-*: initial;
  --text-*: initial;
  --radius-*: initial;
  --breakpoint-*: initial;

  /* 글자 */
  --color-ink: #0e1638;
  --color-ink-body: #26305c;
  --color-ink-label: #3a4778;
  --color-ink-sub: #4b5a95;
  --color-ink-mute: #5e6ca1;
  --color-ink-faint: #9aa3c4;

  /* 선 */
  --color-line: #dde4f6;
  --color-line-soft: #eef1f9;
  --color-line-strong: #c9d3ef;

  /* 바탕 */
  --color-page: #f5f8ff;
  --color-surface: #ffffff;
  --color-sunken: #f1f4fc;
  --color-white: #ffffff;

  /* 브랜드 */
  --color-brand: #2433d6;
  --color-brand-hover: #1d29b8;
  --color-focus: #2f6bff;
  --color-brand-soft: #eaf0ff;
  --color-brand-line: #a9bfff;

  /* 카드 */
  --color-card: #14214f;
  --color-card-deep: #0b1434;
  --color-card-sub: #9fb6ff;

  /* 강조 · 주의 */
  --color-accent: #ff7a1a;
  --color-caution: #c2410c;
  --color-caution-soft: #fff4ec;
  --color-caution-line: #ffd6bd;

  /* 시세 */
  --color-up: #e03229;
  --color-down: #0e6fb3;

  /* 위험 수준: 1단계가 가장 위험(가장 진함), 빈 칸은 회색 */
  --color-risk-1: #b8390a;
  --color-risk-2: #d64f10;
  --color-risk-3: #f26b1d;
  --color-risk-4: #f88b45;
  --color-risk-5: #faab76;
  --color-risk-6: #fcc9a5;
  --color-risk-empty: #e6e9f2;

  /* 고정 */
  --color-like: #ff5a5f;
  --color-kakao: #fee500;

  /* 장식 (투자 스타일 결과·공유 화면 전용) */
  --color-tape-peach: #ffc9a3;
  --color-tape-lime: #dcee6b;
  --color-tape-violet: #c9b2f6;

  /* 글꼴 */
  --font-sans:
    'Pretendard Variable', Pretendard, -apple-system, 'Apple SD Gothic Neo', 'Noto Sans KR',
    sans-serif;
  --font-mono:
    'JetBrains Mono Variable', 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace;

  /* 글자 크기 (px 숫자로 부른다: text-15) */
  --text-12: 0.75rem;
  --text-12--line-height: 1.6;
  --text-13: 0.8125rem;
  --text-13--line-height: 1.6;
  --text-14: 0.875rem;
  --text-14--line-height: 1.6;
  --text-15: 0.9375rem;
  --text-15--line-height: 1.6;
  --text-16: 1rem;
  --text-16--line-height: 1.6;
  --text-18: 1.125rem;
  --text-18--line-height: 1.5;
  --text-20: 1.25rem;
  --text-20--line-height: 1.3;
  --text-24: 1.5rem;
  --text-24--line-height: 1.3;
  --text-30: 1.875rem;
  --text-30--line-height: 1.3;
  --text-44: 2.75rem;
  --text-44--line-height: 1.15;

  /* 자간 */
  --tracking-tight: -0.02em;
  --tracking-tighter: -0.04em;

  /* 모서리 */
  --radius-sm: 6px;
  --radius-md: 10px;
  --radius-lg: 12px;
  --radius-xl: 16px;
  --radius-2xl: 20px;

  /* 그림자 */
  --shadow-hover: 0 18px 30px -20px rgb(14 22 56 / 0.4);
  --shadow-pop: 0 22px 40px -22px rgb(14 22 56 / 0.35);
  --shadow-hero: 0 30px 50px -30px rgb(14 22 56 / 0.6);

  /* 모션 */
  --ease-soft: cubic-bezier(0.2, 0.7, 0.2, 1);
  /* 엿보는 캐릭터 전용 반복 움직임. 평소 가끔 들썩이기(peek-idle), 손 흔들기(peek-wave) */
  --animate-peek-idle: peek-idle 6s ease-in-out 2s infinite;
  --animate-peek-wave: peek-wave 1.2s ease-in-out 0.35s infinite;

  @keyframes peek-idle {
    0%,
    86%,
    100% {
      transform: none;
    }
    91% {
      transform: translateY(-4px);
    }
  }

  @keyframes peek-wave {
    0%,
    100% {
      transform: none;
    }
    50% {
      transform: rotate(-2.5deg);
    }
  }

  /* 투자 스타일 결과 화면 등장(한 번). 그림 → 라벨 → 메모 칩 순서로 붙는다(목업 결과 화면) */
  --animate-result-paper: result-paper 0.6s cubic-bezier(0.22, 0.8, 0.24, 1) both;
  --animate-result-art: result-art 0.9s cubic-bezier(0.25, 1.4, 0.45, 1) 0.15s both;
  --animate-result-tape: result-tape 0.5s cubic-bezier(0.3, 1.6, 0.5, 1) 0.75s both;
  --animate-result-chip: result-chip 0.45s cubic-bezier(0.3, 1.5, 0.5, 1) both;

  @keyframes result-paper {
    from {
      opacity: 0;
      transform: scale(0.9) rotate(3deg);
    }
  }

  @keyframes result-art {
    from {
      opacity: 0;
      transform: scale(0.55) rotate(-8deg);
    }
  }

  @keyframes result-tape {
    from {
      opacity: 0;
      transform: rotate(-10deg) scale(1.4);
    }
  }

  @keyframes result-chip {
    from {
      opacity: 0;
      transform: scale(1.35);
    }
  }

  /* 화면 구간: 900px 이하가 모바일 */
  --breakpoint-desktop: 56.3125rem;
}
```
