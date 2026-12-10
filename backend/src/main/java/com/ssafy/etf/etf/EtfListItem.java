package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 일반 목록의 한 행. 필드 이름·모양은 관심 ETF 목록 행과 같고, 거래대금순 정렬에서만 보이는 거래대금과 검색어와 맞은 방식 {@code matchType}(MVP-S02, 검색어가 없으면
 * {@code null})이 더 있다(MVP-L01 보충).
 * 비율은 소수, 금액은 원 단위다.
 */
public record EtfListItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	// 분류 코드 값은 ERD 표를 따른다. 명세에 값 목록이 나와 FE 타입이 유니언이 된다(EtfApiDocsTest)
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "자산 유형 코드", allowableValues = {
		"STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER"}) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "투자 지역 코드", allowableValues = {
		"DOMESTIC", "US", "OTHER_OVERSEAS"}) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal yieldMultiple,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Boolean shortTermCash,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Integer riskLevel,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "총보수(비율)") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "순자산총액, 원") Long netAssets,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "최근 거래일 종가, 원") Long closePrice,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "등락률") BigDecimal changeRate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "거래대금, 원") Long tradeValue,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "종가 미갱신") boolean stale,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) SearchMatchType matchType) {

	static EtfListItem from(EtfListRow row) {
		return from(row, null);
	}

	static EtfListItem from(EtfListRow row, SearchMatchType matchType) {
		boolean stale = Boolean.TRUE.equals(row.getStale());
		return new EtfListItem(row.getTicker(), row.getName(), row.getAssetClass(), row.getRegion(),
			row.getYieldMultiple(), row.getShortTermCash(), row.getRiskLevel(), EtfRowValues.ratio(row.getTotalFee()),
			row.getNetAssets(), row.getClosePrice(), stale ? null : EtfRowValues.ratio(row.getChangeRate()),
			stale ? null : row.getTradeValue(), stale,
			EtfRowValues.missingReasons(row.getRiskLevel(), row.getRiskMissingReason()), matchType);
	}
}
