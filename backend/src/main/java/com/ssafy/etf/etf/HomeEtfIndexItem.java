package com.ssafy.etf.etf;

import io.swagger.v3.oas.annotations.media.Schema;

/** 홈 캐러셀 카드 한 장. 대표 ETF가 없으면 홈 INDEX 외 필드가 모두 null이다. */
public record HomeEtfIndexItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) HomeIndex homeIndex,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "null이면 대표 없음") String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) String region) {

	static HomeEtfIndexItem of(HomeIndex homeIndex, HomeEtfIndexCandidate candidate) {
		return new HomeEtfIndexItem(homeIndex, candidate.getTicker(), candidate.getName(), candidate.getAssetClass(),
			candidate.getRegion());
	}

	static HomeEtfIndexItem empty(HomeIndex homeIndex) {
		return new HomeEtfIndexItem(homeIndex, null, null, null, null);
	}
}
