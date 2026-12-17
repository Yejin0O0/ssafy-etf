package com.ssafy.etf.community;

import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 게시글 상세 응답 (MVP-C02).
 *
 * @param authorMemberId 작성자 회원 ID. 회원 페이지 링크에 쓴다. 탈퇴하면 null
 * @param authorNickname 작성자 닉네임. 탈퇴하면 null
 * @param characterType  작성자의 현재 투자 성향 유형. 결과가 없으면 null
 * @param updatedAt      수정 시각. 수정한 적 없으면 null
 * @param etfTicker      ETF 태그 종목코드. 없으면 null
 * @param etfIsDelisted  ETF 태그가 상장폐지면 true. etfTicker가 null이면 null
 * @param authorFollowing 보는 회원이 작성자를 팔로우 중인지 (MVP-C18). 비회원·본인 글·탈퇴한 작성자면 null
 */
public record PostDetailItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String content,
	@Schema(nullable = true) Long authorMemberId,
	@Schema(nullable = true) String authorNickname,
	@Schema(nullable = true) String characterType,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime createdAt,
	@Schema(nullable = true) OffsetDateTime updatedAt,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean isOwner,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int commentCount,
	@Schema(nullable = true) String etfTicker,
	@Schema(nullable = true) Boolean etfIsDelisted,
	@Schema(nullable = true, description = "보는 회원이 작성자를 팔로우 중인지. 비회원·본인 글·탈퇴한 작성자면 null")
	Boolean authorFollowing) {
}
