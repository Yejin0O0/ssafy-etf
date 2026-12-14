package com.ssafy.etf.community;

import static com.ssafy.etf.community.PostCreateRequest.CONTENT_MAX_LENGTH;
import static com.ssafy.etf.community.PostCreateRequest.TITLE_MAX_LENGTH;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ssafy.etf.global.text.UserText;
import com.ssafy.etf.global.validation.MaxCodePoints;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotEmpty;

/**
 * 게시글 수정 요청 (MVP-C04). 제목·본문·태그를 모두 보내고, 입력 규칙은 작성({@link PostCreateRequest})과 같다.
 *
 * @param title     앞뒤 공백을 뺀 1~50자(코드 포인트)
 * @param content   앞뒤 공백을 뺀 1~2,000자(코드 포인트)
 * @param etfTicker 수정 뒤의 태그. 빼면 안 되고(생략은 MALFORMED_REQUEST), null이면 태그를 뺀다.
 *                  기존 태그와 같으면 상장폐지됐어도 그대로 둔다
 */
public record PostUpdateRequest(
	@Schema(requiredMode = RequiredMode.REQUIRED) @NotEmpty @MaxCodePoints(TITLE_MAX_LENGTH) String title,
	@Schema(requiredMode = RequiredMode.REQUIRED) @NotEmpty @MaxCodePoints(CONTENT_MAX_LENGTH) String content,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true) @JsonProperty(required = true) String etfTicker) {

	public PostUpdateRequest {
		title = title == null ? null : UserText.normalize(title);
		content = content == null ? null : UserText.normalize(content);
	}
}
