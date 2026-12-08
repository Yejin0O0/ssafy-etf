package com.ssafy.etf.interestetf;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/** 관심 ETF 목록의 한 행. 비율은 소수, 금액은 원 단위다. */
public record InterestEtfListItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	@Schema(nullable = true) String assetClass,
	@Schema(nullable = true) String region,
	@Schema(nullable = true) BigDecimal yieldMultiple,
	@Schema(nullable = true) Boolean shortTermCash,
	@Schema(nullable = true) Integer riskLevel,
	@Schema(nullable = true, description = "총보수, 소수 비율") BigDecimal totalFee,
	@Schema(nullable = true, description = "순자산총액, 원") Long netAssets,
	@Schema(nullable = true, description = "최근 거래일 종가, 원") Long closePrice,
	@Schema(nullable = true, description = "등락률, 소수 비율") BigDecimal changeRate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean stale,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean delisted,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime addedAt,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, String> missingReasons) {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);
	private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

	static InterestEtfListItem from(InterestEtfListRow row) {
		Map<String, String> reasons = row.getRiskLevel() == null && row.getRiskMissingReason() != null
			? Map.of("riskLevel", row.getRiskMissingReason()) : Map.of();
		return new InterestEtfListItem(row.getTicker(), row.getName(), row.getAssetClass(), row.getRegion(),
			row.getYieldMultiple(), row.getShortTermCash(), row.getRiskLevel(), ratio(row.getTotalFee()),
			row.getNetAssets(), row.getClosePrice(), ratio(row.getChangeRate()), Boolean.TRUE.equals(row.getStale()),
			Boolean.TRUE.equals(row.getDelisted()),
			row.getAddedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			reasons);
	}

	private static BigDecimal ratio(BigDecimal percent) {
		return percent == null ? null : percent.divide(PERCENT);
	}
}
