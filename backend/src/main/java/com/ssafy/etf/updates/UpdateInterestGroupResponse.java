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
		description = "이 관심 ETF의 최근 7일 소식 전체. 발표일이 늦은 순. 화면은 처음 3건만 보이고 나머지는 '+N건 더'로 펼친다. "
			+ "기업 공시의 관련 ETF 정보는 이 관심 ETF 안 비중이다")
	List<UpdateListItemResponse> updates,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "'ETF 변경 소식만 보여요'를 붙이는지. 5% 이상 공시 대상 기업이 없거나 상장폐지된 ETF")
	boolean etfChangesOnly) {
// @formatter:on
}
