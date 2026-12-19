package com.ssafy.etf.updates;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 내 관심 ETF 소식의 관심 ETF 한 묶음 (UPD-03).
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateInterestGroupResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "관심 ETF")
	UpdateEtfResponse etf,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "최근 7일 소식 수. '+N건 더'는 totalCount − updates 수")
	int totalCount,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "최신 3건. 발표일이 늦은 순")
	List<UpdateListItemResponse> updates,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "'ETF 변경 소식만 보여요'를 붙이는지. 5% 이상 공시 대상 기업이 없거나 상장폐지된 ETF")
	boolean etfChangesOnly) {
// @formatter:on
}
