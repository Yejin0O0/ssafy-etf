package com.ssafy.etf.etf;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 자연어 검색으로 처리한 검색어의 해석 (MVP-L10). 종목 검색이면 응답에 담지 않는다.
 *
 * @param conditions 조건 빼기({@code drop})를 적용한 뒤 남은 해석 조건
 * @param interpretationKey 조건 빼기 전 해석과 임베딩 인덱스 버전을 가리키는 키. 같은 검색어의 후속 요청에 보낸다
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record SearchInterpretationResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) SearchIntent searchIntent,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<SearchCondition> conditions,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "남은 의미가 있는지. 거짓이면 유사도를 쓰지 않는다") boolean hasRemainingMeaning,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String interpretationKey) {
// @formatter:on
}
