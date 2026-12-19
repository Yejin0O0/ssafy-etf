package com.ssafy.etf.updates;

import java.time.Instant;
import java.util.List;

/**
 * submissions JSON {@code filings.recent}의 공시 한 건.
 *
 * @param acceptedAt 접수 시각({@code acceptanceDateTime}, UTC)
 * @param items 8-K 항목 번호(예: 2.02). 없으면 빈 목록
 */
public record SecFiling(String accessionNumber, String form, List<String> items, Instant acceptedAt,
	String primaryDocument) {
}
