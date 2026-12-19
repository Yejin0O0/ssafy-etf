package com.ssafy.etf.updates;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식 해설의 항목 하나. 근거문장은 원문 발췌에 그대로 있는 문장이다(UPD-05 보충 '원문 근거와 출처').
 */
public record UpdateExplanationItemResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "원문 사실을 풀어 쓴 한 문장") String sentence,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "근거문장. 원문 그대로") String evidence) {
}
