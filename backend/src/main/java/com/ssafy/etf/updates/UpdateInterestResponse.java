package com.ssafy.etf.updates;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 내 관심 ETF 소식 (UPD-03). 회원에게만 온다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateInterestResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "관심 ETF가 하나라도 있는지. false면 '관심 ETF를 등록해 보세요'")
	boolean hasInterestEtfs,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "소식이 있는 관심 ETF 묶음. 가장 최근 소식의 발표일이 늦은 순")
	List<UpdateInterestGroupResponse> groups,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "최근 7일 변화 없는 상장 중인 관심 ETF. 관심 ETF로 담은 순(최근 순)")
	List<UpdateQuietEtfResponse> quietEtfs) {
// @formatter:on
}
