package com.ssafy.etf.updates;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식 해설 (UPD-06, updates-content.md 5절). 원문 발췌는 담지 않는다. 근거문장 밖의 원문은 원문 링크로 본다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateExplanationResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "한줄요약")
	String summary,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "항목 최대 3개")
	List<UpdateExplanationItemResponse> items,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "용어 풀이 최대 2개")
	List<UpdateExplanationTermResponse> terms) {
// @formatter:on
}
