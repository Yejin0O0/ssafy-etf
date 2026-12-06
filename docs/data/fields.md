# 출처별 응답 필드

> 원본: 노션 「2026-11-19 · 기획 회의」 (2026-12-03 내보내기에서 이전)

> 회의 당시 실제 응답에서 정리한 Key 목록이다. 수집 배치를 구현할 때 실제 응답과 다시 대조한다.
>
> KRX·ETFro 행의 예시값은 형식만 맞춘 **가짜 값**이다(종목코드 `000000`, 이름 '테스트 ETF 01' 등). 이용 조건상 실제 응답값을 레포에 두지 않는다([CONTRIBUTING.md](../../CONTRIBUTING.md#스크린샷과-데이터)). 분류 경로 같은 출처의 분류 어휘는 형식 설명을 위해 그대로 둔다.

*출처 최소화 구성안 아래 섹션*

**ETFro JSON 하나에 시세·NAV·보수·구성종목·분배금이 다 들어 있다**

확인 기준 2026-11-19 · ETFro는 실제 응답, KRX·한투는 공식/오픈소스 예제 코드, SEC는 공식 스펙 기준 · ⚠ = 실제 호출로 한 번 더 확인 필요 · KRX·한투는 숫자도 문자열로 옴 (KRX는 "1,234"처럼 콤마 포함)

> 실제 배치의 KRX Open API 및 ETFro 원본 Key와 MVP 기능 연결은 [MVP 데이터 필드 매핑](field-mapping.md)을 우선 참고한다. 아래 KRX 웹 응답과 Open API는 별개다.

## KRX 정보데이터시스템 · JSON

`{ "output": [ {…}, … ] }`  요청마다 bld 값이 다름

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| **기본정보 · MDCSTAT04601** |  |  |
| ISU_CD | 표준코드 (ISIN) | KR7000000000 |
| ISU_SRT_CD | 단축코드 | 000000 |
| ISU_ABBRV · ISU_ENG_NM | 종목 약명 · 영문명 | 테스트 ETF 01 |
| ETF_OBJ_IDX_NM | 기초지수명 |  |
| IDX_MKT_CLSS_NM · IDX_ASST_CLSS_NM | 시장 · 자산 분류 | 해외 · 주식 |
| COM_ABBRV | 운용사 | 테스트자산운용 |
| ETF_TOT_FEE | 총보수 (%) |  |
| LIST_DD · LIST_SHRS | 상장일 · 상장 좌수 |  |
| CU_QTY | CU 수량 |  |
| ETF_REPLICA_METHD_TP_CD | 복제 방법 | 실물 / 합성 |
| TAX_TP_CD | 과세 유형 |  |
| **전종목 시세 · MDCSTAT04301** |  |  |
| TDD_CLSPRC | 종가 | "10,000" |
| CMPPREVDD_PRC · FLUC_RT | 전일 대비 · 등락률 |  |
| NAV | NAV |  |
| TDD_OPNPRC · TDD_HGPRC · TDD_LWPRC | 시가 · 고가 · 저가 |  |
| ACC_TRDVOL · ACC_TRDVAL | 거래량 · 거래대금 |  |
| MKTCAP | 시가총액 |  |
| INVSTASST_NETASST_TOTAMT | 순자산총액 |  |
| OBJ_STKPRC_IDX | 기초지수 값 |  |
| **구성종목 (PDF) · MDCSTAT05001** |  |  |
| COMPST_ISU_CD | 구성종목 코드 | ISIN·티커 섞여 옴 |
| COMPST_ISU_NM | 구성종목명 | Test Corp A |
| COMPST_ISU_CU1_SHRS | 1CU당 수량 |  |
| VALU_AMT · COMPST_AMT | 평가금액 | 해외 종목은 '-' |
| COMPST_RTO | 구성비중 (%) | 해외 종목은 '-' |
| **투자자별 일별 · MDCSTAT04902** |  |  |
| TRD_DD | 거래일 |  |
| NUM_ITM_VAL21 ~ 25 | 투자자 구분별 값 | 이름 없는 키 ⚠ |

## 한국투자증권 Open API · JSON

`{ "rt_cd": "0", "msg1", "output" | "output1", "output2": [ … ] }`

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| **공통** |  |  |
| rt_cd · msg_cd · msg1 | 성공 여부 · 메시지 | rt_cd "0" = 성공 |
| **ETF/ETN 현재가 · output** |  |  |
| stck_prpr | 현재가 |  |
| prdy_vrss · prdy_ctrt | 전일 대비 · 대비율 |  |
| stck_oprc · stck_hgpr · stck_lwpr | 시가 · 고가 · 저가 |  |
| acml_vol | 누적 거래량 |  |
| nav · prdy_last_nav | NAV · 전일 최종 NAV |  |
| dprt | 괴리율 |  |
| trc_errt | 추적 오차율 |  |
| etf_ntas_ttam | 순자산 총액 |  |
| lstn_stcn | 상장 주수 |  |
| etf_cnfg_issu_cnt | 구성 종목 수 |  |
| etf_cu_unit_scrt_cnt | CU 단위 증권 수 |  |
| etf_dvdn_cycl | 분배 주기 | 지급 이력은 없음 |
| etf_div_name · etf_rprs_bstp_kor_isnm | ETF 분류 · 대표 업종 |  |
| etf_trc_ert_mltp | 추적 수익률 배수 | 레버리지 구분 |
| **구성종목시세 · output1 (ETF 1건)** |  |  |
| stck_prpr · nav · etf_ntas_ttam | 현재가 · NAV · 순자산 |  |
| etf_cnfg_issu_cnt | 구성 종목 수 | 해외 ETF는 0건이었음 |
| **구성종목시세 · output2 (종목별 배열)** |  |  |
| stck_shrn_iscd · hts_kor_isnm | 종목코드 · 종목명 | 005930 · 삼성전자 |
| stck_prpr · prdy_ctrt | 종목 현재가 · 등락률 |  |
| etf_cnfg_issu_rlim | 구성 비중 (%) |  |
| etf_vltn_amt | ETF 안 평가금액 |  |
| hts_avls | 시가총액 |  |
| **투자자 일별 매매동향** |  |  |
| prsn_ntby_qty | 개인 순매수 수량 |  |
| prsn_ntby_tr_pbmn | 개인 순매수 거래대금 | 단위 확인 ⚠ |
| prsn_shnu_vol · prsn_seln_vol | 개인 매수량 · 매도량 |  |

## ETFro (KG제로인) · JSON

`/etf/{6자리코드}.json` 중첩 객체 1개 (실제 응답 구조, 예시값은 가짜)

분류 필드(`classification.*`)로 서비스 분류 태그를 만드는 규칙은 [classification.md](classification.md)에 있다.

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| **기본** |  |  |
| code | 종목코드 | "000000" (문자열) |
| isin · name · name_en | ISIN · 이름 | 테스트 ETF 01 |
| as_of | 기준일 | 20261118 (숫자) |
| provider · index_name | 운용사 · 기초지수 |  |
| listed_date | 상장일 |  |
| **quote · 마지막 확정 종가** |  |  |
| quote.close · change_rate_pct | 종가 · 등락률 | 10000.0 · 1.23 |
| quote.nav · nav_disparity_pct | NAV · 괴리율 | 9990.12 · 0.1 |
| quote.net_asset · market_cap | 순자산 · 시가총액 (원) |  |
| quote.volume · amount | 거래량 · 거래대금 |  |
| quote.cu_unit · listed_stocks | CU · 상장 좌수 |  |
| **보수 · 분류 · 수익률** |  |  |
| fees_pct.ter | 총보수+기타비용 (%) | 0.1234 |
| fees_pct.ter_excluding_other_costs | 총보수 (기타비용 제외, %) |  |
| fees_pct.trading_cost | 거래비용 (%) |  |
| fees_pct.components.운용보수 등 | 보수 항목별 (%) | 키가 한글 |
| classification.asset_path | 자산 분류 경로 | 주식 > 시장대표 > 시장대표 |
| classification.market_path | 시장 분류 | 해외 > 북미 > 미국 |
| classification.theme · theme_code | 세부 자산 분류 · 코드 | 종합주식 · 0101999 |
| classification.replication · yield_multiple | 복제 방법 · 배수 | 실물(패시브) · 1.0 |
| returns_pct.1D ~ 2Y | 기간 수익률 (%) |  |
| **holdings · 구성종목** |  |  |
| holdings.as_of · count | 구성 기준일 · 종목 수 | 20261118 · 10 |
| holdings.disclosure.policy | 공개 범위 | "all" (현금 제외 전 종목) |
| holdings.items[].code | 티커 | TSTA |
| holdings.items[].name · name_ko | 이름 · 한글명 | Test Corp A · 테스트 A |
| holdings.items[].weight_pct | 비중 (%) | 12.3456 |
| holdings.items[].evaluation_price | 평가금액 (원) |  |
| holdings.items[].unit1_cu_stocks | 1CU당 수량 | 100.5 |
| holdings.items[].market | 시장 | 해외(나스닥) |
| holdings.top[] | 상위 10개 | items와 같은 구조 |
| holdings.turnover.added · removed | 편입 · 편출 |  |
| **분배금 · 자금 흐름 · 기타** |  |  |
| distributions.recent[] | 분배금 이력 | payment_ymd(지급기준일) · actual_ymd(실지급일) · distribution(주당 분배금) |
| distributions.ttm_pay_count | 최근 12개월 지급 횟수 |  |
| distributions.ttm_distribute_rt_pct | 12개월 분배율 (%) |  |
| flows.periods.1D ~ 1Y | 자금 순유입 (원) |  |
| pension.* | 연금 계좌 적격 | true / false |
| source.publisher | 출처 표기 | 제로인 (ZEROIN) |

## FMP Company Profile · JSON

`/stable/profile?symbol=NVDA` → `[ { … } ]` 배열의 첫 항목

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| symbol · companyName | 티커 · 회사명 | NVDA · NVIDIA Corporation |
| price · change · changePercentage | 가격 · 변동 | ⚠ 구버전은 changes |
| marketCap | 시가총액 (USD) | ⚠ 구버전은 mktCap |
| sector · industry | 섹터 · 업종 | Technology · Semiconductors |
| website · description · ceo | 홈페이지 · 소개 · CEO |  |
| country · exchange · currency | 국가 · 거래소 · 통화 | US · NASDAQ · USD |
| isin · cusip · cik | 식별자 | N-PORT와 연결용 |
| image | 로고 URL |  |
| ipoDate | 상장일 |  |
| isEtf · isFund · isAdr | 상품 구분 | true / false |
| isActivelyTrading | 거래 중 여부 |  |

## 공공데이터포털 증권상품시세 (예비) · XML 기본, JSON 선택

`response.body.items.item[]` · 다음 영업일 오후 1시 이후 갱신

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| basDt | 기준일 | 20261116 |
| srtnCd · isinCd | 단축코드 · ISIN |  |
| itmsNm | 종목명 |  |
| bssIdxIdxNm | 기초지수명 |  |
| clpr · vs · fltRt | 종가 · 대비 · 등락률 | ⚠ |
| nav | NAV | ⚠ |
| trqu · trPrc | 거래량 · 거래대금 | ⚠ |
| mrktTotAmt · nPptTotAmt | 시가총액 · 순자산총액 | ⚠ |
| bssIdxClpr | 기초지수 종가 | ⚠ |

## SEC EDGAR N-PORT · XML

`edgarSubmission > formData > genInfo · fundInfo · invstOrSecs`

| Key | 뜻 | 예시 · 비고 |
| --- | --- | --- |
| **genInfo · 펀드와 보고 기간** |  |  |
| seriesName · seriesId | 펀드명 · 시리즈 ID | 티커는 별도 매핑 파일 |
| regName · regCik | 운용 법인 · CIK |  |
| repPdEnd · repPdDate | 회계기간 말 · 보고 기준일 | 분기 말, 약 60일 지연 |
| **fundInfo · 펀드 규모** |  |  |
| totAssets · totLiabs · netAssets | 총자산 · 부채 · 순자산 (USD) |  |
| **invstOrSec · 보유 종목마다 반복** |  |  |
| name · title | 발행사명 · 증권명 | NVIDIA Corp |
| lei · cusip | LEI · CUSIP |  |
| identifiers/isin@value | ISIN (속성값) | 값이 태그 속성에 있음 |
| identifiers/ticker@value | 티커 (속성값) | 없을 수 있음 ⚠ |
| balance · units | 보유 수량 · 단위 | units NS = 주 |
| curCd | 통화 | USD |
| valUSD | 평가금액 (USD) |  |
| pctVal | 순자산 대비 비중 (%) | 이미 % 값 |
| assetCat · issuerCat | 자산 · 발행사 유형 | EC = 보통주 |
| invCountry | 투자 국가 | US |
| payoffProfile · fairValLevel | 롱/숏 · 공정가치 등급 |  |

## 그 밖의 형식 · CSV · XLSX · FTP

파일 위쪽 몇 줄은 펀드 정보, 그 아래가 열 머리글

| 파일 | 열 (Key) | 비고 |
| --- | --- | --- |
| iShares IVV · CSV | Ticker, Name, Sector, Asset Class, Market Value, Weight (%), Notional Value, Quantity, Price, Location, Exchange, Currency, FX Rate, Market Currency | 위 9줄 안팎이 펀드 정보 (Fund Holdings as of 등) ⚠ |
| State Street SPY · XLSX | Name, Ticker, Identifier, SEDOL, Weight, Sector, Shares Held, Local Currency | 위 4줄 안팎이 펀드 정보 ⚠ |
| KODEX (삼성) · XLSX | 종목명·종목코드·수량·비중·평가금액 계열 | 비중이 소수 (예: 0.1234). 열 이름 미확인 ⚠ |
| 코스콤 ETF PDF · FTP | 레이아웃 미공개 | 문의 답변 대기 |
