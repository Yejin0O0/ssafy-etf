package com.ssafy.etf.community;

import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 댓글 목록의 댓글 하나 (MVP-C06).
 *
 * @param authorMemberId 작성자 회원 ID. 회원 페이지 링크에 쓴다. 탈퇴하면 null
 * @param authorNickname 작성자 닉네임. 탈퇴하면 null
 * @param characterType  작성자의 현재 투자 성향 유형. 결과가 없으면 null
 * @param updatedAt      수정 시각. 수정한 적 없으면 null
 * @param isOwner        로그인한 회원이 작성자 본인이면 true. 탈퇴한 회원의 댓글은 언제나 false
 */
public record CommentItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String content,
	@Schema(nullable = true) Long authorMemberId,
	@Schema(nullable = true) String authorNickname,
	@Schema(nullable = true) String characterType,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime createdAt,
	@Schema(nullable = true) OffsetDateTime updatedAt,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean isOwner) {
}
