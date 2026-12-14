package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.NavigableMap;

/**
 * 위험 수준 계산에 쓰는 ETF 하나의 실제 종가 (risk-level.md 1-1). KRX 시세 행({@code etf_price_daily})만 담고, 종가 미갱신으로 유지한 값은
 * 담지 않는다.
 *
 * @param closes 기준일별 실제 종가. 계산 기간 안의 날만 있어도 된다
 * @param firstAppearance 그 ETF의 KRX 시세 행이 처음 저장된 날(첫 등장일). 없으면 {@code null}
 * @param observableBeforeFirstAppearance 첫 등장일 앞의 계산 기간 안 모든 거래일이 그 종목 기준으로 관측 가능했다
 */
public record PriceHistory(NavigableMap<LocalDate, Long> closes, LocalDate firstAppearance,
	boolean observableBeforeFirstAppearance) {
}
