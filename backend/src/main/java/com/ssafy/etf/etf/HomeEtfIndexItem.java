package com.ssafy.etf.etf;

import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 홈 캐러셀 카드 한 장. 대표 ETF가 없으면 홈 INDEX 외 ETF 필드가 모두 null이다. 대표 없음은 {@code ticker}로만 판단한다:
 * 대표가 있어도 자산 유형·지역이 미확인이면 null이다(테마·커버드콜 축은 두 값을 조건으로 쓰지 않는다).
 * {@code missingReasons}는 ETF 응답 공통 규칙(ADR 0027)으로 항상 두며, 지금 담을 사유가 없어 {@code {}}다.
 */
public record HomeEtfIndexItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) HomeIndex homeIndex,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = TICKER) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = EMPTY_ONLY) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = UNKNOWN) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = UNKNOWN) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons) {

	private static final String TICKER = "null이면 대표 없음. 대표 없음은 이 필드로만 판단한다";
	private static final String EMPTY_ONLY = "대표 없음이면 null";
	private static final String UNKNOWN = "대표 없음이거나 미확인이면 null. 대표 없음은 ticker로 판단한다";

	static HomeEtfIndexItem of(HomeIndex homeIndex, HomeEtfIndexCandidate candidate) {
		return new HomeEtfIndexItem(homeIndex, candidate.getTicker(), candidate.getName(), candidate.getAssetClass(),
			candidate.getRegion(), Map.of());
	}

	static HomeEtfIndexItem empty(HomeIndex homeIndex) {
		return new HomeEtfIndexItem(homeIndex, null, null, null, null, Map.of());
	}
}
