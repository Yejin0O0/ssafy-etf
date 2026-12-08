package com.ssafy.etf.interestetf;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import com.ssafy.etf.etf.EtfRowValues;
import com.ssafy.etf.etf.MissingReason;

import io.swagger.v3.oas.annotations.media.Schema;

/** 관심 ETF 목록의 한 행. 비율은 소수, 금액은 원 단위다. */
public record InterestEtfListItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal yieldMultiple,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Boolean shortTermCash,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Integer riskLevel,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "총보수(비율)") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "순자산총액, 원") Long netAssets,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "최근 거래일 종가, 원") Long closePrice,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "등락률") BigDecimal changeRate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean stale,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean delisted,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime addedAt,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons) {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	static InterestEtfListItem from(InterestEtfListRow row) {
		boolean stale = Boolean.TRUE.equals(row.getStale());
		return new InterestEtfListItem(row.getTicker(), row.getName(), row.getAssetClass(), row.getRegion(),
			row.getYieldMultiple(), row.getShortTermCash(), row.getRiskLevel(), EtfRowValues.ratio(row.getTotalFee()),
			row.getNetAssets(), row.getClosePrice(), stale ? null : EtfRowValues.ratio(row.getChangeRate()), stale,
			Boolean.TRUE.equals(row.getDelisted()),
			row.getAddedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			EtfRowValues.missingReasons(row.getRiskLevel(), row.getRiskMissingReason()));
	}
}
