package com.ssafy.etf.datacollect;

import java.util.List;
import java.util.Map;

/**
 * KRX 기준일 하나의 검증 결과 (data-pipeline.md 검증 규칙).
 */
public sealed interface KrxDayValidation {

	/** ② 데이터 미반영: 0건이거나 응답 기준일이 없거나 요청 날짜와 다르다 */
	record NotReflected(String reason) implements KrxDayValidation {
	}

	/** ④ 검증 실패로 그 기준일 전체를 저장하지 않는다: 건수 급감이나 제외 행 1% 초과 */
	record Rejected(String reason, int totalCount, int excludedRowCount) implements KrxDayValidation {
	}

	/**
	 * 저장할 기준일.
	 *
	 * @param rows 저장할 행
	 * @param excludedTickers 제외한 종목코드와 사유. {@code batch_failed_item}에 ④로 남긴다
	 * @param unidentifiedRowCount 종목코드가 비었거나 형식이 맞지 않아 제외한 행 수. 어느 종목인지 몰라 개수만 센다
	 * @param excludedRowCount 제외한 행 전체 수(중복 코드는 행마다 센다)
	 * @param totalCount 받은 행 수. 다음 거래일 90% 검사의 비교 건수다
	 * @param countCheckSkipped 직전 거래일 비교 건수가 없어 90% 검사를 하지 못했다
	 * @param navNulledCount NAV가 0 이하·결측이라 {@code null}로 둔 종목 수
	 */
	record Accepted(List<KrxPriceRow> rows, Map<String, String> excludedTickers, int unidentifiedRowCount,
		int excludedRowCount, int totalCount, boolean countCheckSkipped, int navNulledCount)
		implements
			KrxDayValidation {
	}
}
