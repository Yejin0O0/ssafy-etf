package com.ssafy.etf.updates;

import java.time.LocalDate;

/**
 * 한국은행 ECOS Open API. 기준금리(통계표 {@code 722Y001}, 항목 {@code 0101000}) 일별 값을 받는다(updates-sources.md 5절).
 */
public interface EcosClient {

	/** from부터 to까지(한국 날짜, 양끝 포함) 일별 기준금리 응답 JSON 원문. 실패하면 {@link UpdateCallException} */
	String baseRates(LocalDate from, LocalDate to);
}
