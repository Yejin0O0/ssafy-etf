package com.ssafy.etf.community;

import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 게시글 목록 항목 (MVP-C01).
 *
 * @param authorMemberId 작성자 회원 ID. 회원 페이지 링크에 쓴다. 탈퇴하면 null
 * @param authorNickname 작성자 닉네임. 탈퇴하면 null
 * @param characterType 작성자의 현재 투자성향 유형 코드. 결과가 없으면 null
 * @param etfTicker     ETF 태그 종목코드. 없으면 null
 * @param etfIsDelisted ETF 태그가 상장폐지면 true. etfTicker가 null이면 null
 */
public record PostSummaryItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
	@Schema(nullable = true) Long authorMemberId,
	@Schema(nullable = true) String authorNickname,
	@Schema(nullable = true) String characterType,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime createdAt,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int commentCount,
	@Schema(nullable = true) String etfTicker,
	@Schema(nullable = true) Boolean etfIsDelisted) {
}
