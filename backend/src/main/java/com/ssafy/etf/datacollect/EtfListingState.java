package com.ssafy.etf.datacollect;

import java.time.LocalDate;

/**
 * 준비 테이블 한 종목의 상장 상태와 유예 시작일. 상장폐지 감지가 그날 목록과 비교하는 데 쓴다.
 *
 * @param missingSince 처음 빠진 거래일(2거래일 유예). 목록에 있으면 {@code null}
 */
public record EtfListingState(String ticker, ListingStatus listingStatus, LocalDate missingSince) {
}
