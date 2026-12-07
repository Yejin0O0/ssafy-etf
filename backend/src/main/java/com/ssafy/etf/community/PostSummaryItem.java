package com.ssafy.etf.community;

import java.time.OffsetDateTime;

/**
 * 게시글 목록 항목 (MVP-C01).
 *
 * @param characterType 작성자의 현재 투자성향 유형 코드. 결과가 없으면 null
 * @param etfTicker     ETF 태그 종목코드. 없으면 null
 * @param etfIsDelisted ETF 태그가 상장폐지면 true. etfTicker가 null이면 null
 */
public record PostSummaryItem(
	long id,
	String title,
	String authorNickname,
	String characterType,
	OffsetDateTime createdAt,
	int commentCount,
	String etfTicker,
	Boolean etfIsDelisted) {
}
