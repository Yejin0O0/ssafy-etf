package com.ssafy.etf.etf;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 비교 후보 ETF (CMP-03). 같은 지수 ETF와 주요 종목 겹침 ETF를 각 최대 3개씩 준다. 후보가 없는 목록은 빈 배열이다.
 * 행의 이유 문구는 FE가 만든다. 상장폐지 ETF나 추종 배수가 미확인인 ETF가 기준이면 두 목록 모두 빈 배열이다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record EtfCompareCandidatesResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "같은 지수 ETF. 순자산총액 큰 순, 최대 3개") List<SameIndexCandidate> sameIndex,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "주요 종목 겹침 ETF. 겹친 개수 많은 순 → 순자산총액 큰 순, 최대 3개. 같은 지수 ETF는 빠진다")
	List<HoldingOverlapCandidate> holdingOverlap) {
// @formatter:on
}
