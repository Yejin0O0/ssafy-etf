package com.ssafy.etf.datacollect;

import java.time.LocalDate;

/**
 * {@code market_holiday}의 한 행. 토·일요일이 아닌 국내 휴장일이다 (data-pipeline.md '휴장일').
 *
 * @param date 휴장일
 * @param name 휴장 사유. 없으면 {@code null}
 */
public record MarketHoliday(LocalDate date, String name) {
}
