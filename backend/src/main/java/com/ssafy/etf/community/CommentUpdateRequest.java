package com.ssafy.etf.community;

import com.ssafy.etf.global.text.UserText;
import com.ssafy.etf.global.validation.MaxCodePoints;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

/**
 * 댓글 수정 요청 (MVP-C08). 입력 규칙은 작성(MVP-C07)과 같다. 만들 때 본문을 공통 규칙으로 정리하고, 검증은 정리한 값에 한다.
 *
 * @param content 앞뒤 공백을 뺀 1~500자(코드 포인트). 가운데 공백·줄바꿈은 둔다
 */
public record CommentUpdateRequest(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotEmpty @MaxCodePoints(CONTENT_MAX_LENGTH) String content) {

	public static final int CONTENT_MAX_LENGTH = CommentCreateRequest.CONTENT_MAX_LENGTH;

	public CommentUpdateRequest {
		content = content == null ? null : UserText.normalize(content);
	}
}
