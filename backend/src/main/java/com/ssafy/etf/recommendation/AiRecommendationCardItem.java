package com.ssafy.etf.recommendation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.ssafy.etf.etf.MissingReason;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * AI 추천 카드의 ETF 하나 (MVP-L06). 위험 수준과 총보수는 카드 필수값이라 비지 않는다. 비율은 소수다.
 */
public record AiRecommendationCardItem(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "총보수(비율)") BigDecimal totalFee,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "위험 수준. 1이 가장 위험하다") int riskLevel,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "자산 유형 코드", allowableValues = {
		"STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER"}) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "투자 지역 코드", allowableValues = {
		"DOMESTIC", "US", "OTHER_OVERSEAS"}) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = TOP_HOLDINGS) List<String> topHoldings,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = DATA_BASE_DATE) LocalDate dataBaseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons) {

	static final String TOP_HOLDINGS = "현금·파생을 뺀 상위 구성종목명. 최대 3개";
	static final String DATA_BASE_DATE = "카드 데이터 기준일(가격 기준일과 ETFro 마지막 성공 수집일 중 오래된 날)";

	public AiRecommendationCardItem {
		topHoldings = List.copyOf(topHoldings);
		missingReasons = Map.copyOf(missingReasons);
	}
}
