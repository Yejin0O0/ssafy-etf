package com.ssafy.etf.interestetf;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import com.ssafy.etf.etf.EtfMissingKeys;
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
	private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

	static InterestEtfListItem from(InterestEtfListRow row) {
		boolean stale = Boolean.TRUE.equals(row.getStale());
		return new InterestEtfListItem(row.getTicker(), row.getName(), row.getAssetClass(), row.getRegion(),
			row.getYieldMultiple(), row.getShortTermCash(), row.getRiskLevel(), ratio(row.getTotalFee()),
			row.getNetAssets(), row.getClosePrice(), stale ? null : ratio(row.getChangeRate()), stale,
			Boolean.TRUE.equals(row.getDelisted()),
			row.getAddedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			missingReasons(row));
	}

	private static Map<String, MissingReason> missingReasons(InterestEtfListRow row) {
		// 위험 수준은 CHECKING일 때만 사유를 담고, 그 밖의 결측은 미확인으로 보고 담지 않는다 (risk-level.md 1-4).
		if (row.getRiskLevel() != null) {
			return Map.of();
		}
		return MissingReason.parse(row.getRiskMissingReason())
			.filter(reason -> reason == MissingReason.CHECKING)
			.map(reason -> Map.of(EtfMissingKeys.RISK_LEVEL, reason))
			.orElseGet(Map::of);
	}

	private static BigDecimal ratio(BigDecimal percent) {
		return percent == null ? null : percent.divide(PERCENT);
	}
}
