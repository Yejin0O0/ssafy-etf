---
요구사항 ID: "MVP-D01, MVP-W03"
대분류: "추천"
중분류: "ETF 데이터"
소분류: "상장 상태"
기능: "상장폐지일 수집"
기능 설명: "상장폐지로 감지한 종목의 폐지일을 ETFro 종목 JSON에서 찾아 기록한다. 못 찾으면 비워 두고 다음 배치마다 다시 찾는다."
제한사항: "ETFro 종목 JSON(/etf/{코드}.json)의 delisted.date에서 찾는다. 상장폐지 종목의 JSON에만 이 키가 있고 폐지 뒤 약 4개월이 지나면 404가 된다. 404·키 없음은 실패로 세지 않고 못 찾은 것으로 본다. 호출 간격은 기존 ETFro 수집 설정(etf.etfro.call-interval)을 따른다. 폐지일을 못 찾으면 delisted_on을 비워 두고 '상장폐지'만 표시한다. 결과는 준비 테이블(etf_staging)에 쓰고 공개는 etf-data/08이 한다. 실제 API로 받은 KRX·ETFro 수치와 응답 내용은 코드·테스트·커밋·Issue·PR·리뷰에 표시하지 않는다. 테스트는 가짜 응답으로 만든다(CONTRIBUTING '스크린샷과 데이터')."
접근권한: "시스템(내부 데이터)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: ["#224"]
---

# 상장폐지일 수집

## 무엇을 만드는가

[배치 설계](../../../docs/design/data-pipeline.md) '신규 상장·상장폐지'의 폐지일과 [필드 매핑](../../../docs/data/field-mapping.md)의 상장폐지일 행(`delisted.date`)을 구현한다.

- 대상: `listing_status`가 `DELISTED`이고 `delisted_on`이 비어 있는 종목.
- 그 종목의 ETFro JSON을 불러 `delisted.date`(`yyyyMMdd` 숫자)가 있으면 `delisted_on`에 기록한다. 404이거나 `delisted`가 없으면 비워 두고 다음 배치에서 다시 찾는다.
- 되돌리기(상장 상태로 돌아간 종목의 폐지일 지우기)는 `#224`에서 이미 한다.

## 수용 기준

- [ ] 상장폐지로 감지한 종목의 JSON에 `delisted.date`가 있으면 `delisted_on`에 그 날짜가 기록된다.
- [ ] JSON이 404이거나 `delisted`가 없으면 `delisted_on`은 비어 있고, 실패 종목으로 기록하지 않으며, 다음 배치에서 다시 찾는다.
- [ ] 폐지일을 이미 기록한 종목은 다시 부르지 않는다.
- [ ] 상장 상태인 종목은 부르지 않고 바뀌지 않는다.
- [ ] 네트워크 오류·5xx는 그 종목만 건너뛰고 다음 배치에서 다시 찾는다(배치 전체를 실패로 만들지 않는다).

## Comments

- 2026-12-13: `01`에서 뗐다. 폐지일은 상장폐지 HTML 표에서만 확인됐고, 종목코드와 연결하는 방법은 실측(C8)이 필요하다.
- 2026-12-14: C8 실측. 상장폐지 목록 HTML(`/etf/delisted/`)은 한 장에 전 행이 있고 행마다 종목코드 칸과 `yyyyMMdd` 정렬값이 있어 연결할 수 있다. 같은 폐지일이 최근 폐지 종목의 JSON `delisted.date`에도 있고(표와 모두 일치), 감지(2거래일)보다 JSON이 남는 기간(약 4개월)이 길어 HTML 파싱 대신 JSON을 쓴다. 이용 조건은 robots.txt 전체 허용·별도 약관 없음으로 JSON과 같다. `ready-for-agent`로 바꿨다.
