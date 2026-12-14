package com.ssafy.etf.community;

import com.ssafy.etf.global.text.UserText;
import com.ssafy.etf.global.validation.MaxCodePoints;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

/**
 * 게시글 작성 요청 (MVP-C03). 만들 때 제목·본문을 공통 규칙으로 정리하고, 검증은 정리한 값에 한다.
 * {@code @NotBlank}는 Java 공백 판단을 써서 정리 규칙과 맞지 않아 {@code @NotEmpty}로 빈 값만 거절한다.
 *
 * @param title     앞뒤 공백을 뺀 1~50자(코드 포인트)
 * @param content   앞뒤 공백을 뺀 1~2,000자(코드 포인트)
 * @param etfTicker 상장 ETF 종목코드. 태그를 붙이지 않으면 null. 없거나 상장폐지면 ETF_NOT_SELECTABLE
 */
public record PostCreateRequest(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotEmpty @MaxCodePoints(TITLE_MAX_LENGTH) String title,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotEmpty @MaxCodePoints(CONTENT_MAX_LENGTH) String content,
	@Schema(nullable = true) String etfTicker) {

	public static final int TITLE_MAX_LENGTH = 50;
	public static final int CONTENT_MAX_LENGTH = 2000;

	public PostCreateRequest {
		title = title == null ? null : UserText.normalize(title);
		content = content == null ? null : UserText.normalize(content);
	}
}
