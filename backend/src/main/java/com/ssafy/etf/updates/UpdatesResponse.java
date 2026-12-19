package com.ssafy.etf.updates;

import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * ETF 소식 화면 전체 (UPD-01~04). 전체 소식은 페이지 없이 최근 7일을 한 번에 준다(API 규약 3절).
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdatesResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "기준 시각(+09:00). 출처별(DART, SEC, BOK, ETF 공개) 마지막 성공 수집 시각 중 가장 오래된 것. "
			+ "한 번도 성공하지 않은 출처가 있으면 null")
	OffsetDateTime asOf,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "상단 카드")
	UpdateHeadlineResponse headline,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "내 관심 ETF 소식. 비회원은 null")
	UpdateInterestResponse interest,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "전체 소식 줄. 정렬된 순서 그대로 보인다")
	List<UpdateMarketRowResponse> market) {
// @formatter:on
}
