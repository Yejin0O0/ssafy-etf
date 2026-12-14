package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * ETF 상세의 공개 데이터 (MVP-D01·D02·D03·D04·D05·D06·D07). 회원별 데이터(관심 ETF 여부·평가)는 담지 않는다(공개 응답을 캐시할 수 있게).
 * 기초지수는 KRX 지수명, 없으면 ETFro 지수명이다. 분류 태그는 원본 코드로 내려주고 화면 문구는 FE가 만든다. 테마는 없으면 [], 미확인이면 null이다.
 * 국내 ETF의 환헤지 여부와 모르는 상장폐지일은 null이다. 상장폐지 ETF의 수익률은 값과 기준일이, 위험 영역은 값이 모두 null이고, 구성종목은 빈 목록이다.
 */
public record EtfDetailResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "운용사") String issuer,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "기초지수") String indexName,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "자산 유형 코드", allowableValues = {
		"STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER"}) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "투자 지역 코드", allowableValues = {
		"DOMESTIC", "US", "OTHER_OVERSEAS"}) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "테마") List<String> themes,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "환헤지") Boolean currencyHedged,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "상장일") LocalDate listedDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"LISTED", "DELISTED"}) String listingStatus,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "상장폐지일") LocalDate delistedOn,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDetailPrice price,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "기간 수익률") EtfDetailReturns returns,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "구성종목") EtfDetailHoldings holdings,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "분배금") EtfDetailDistributions distributions,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "위험 수준") EtfDetailRisk risk,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "비용. 상장폐지면 값과 기준일이 모두 null") EtfDetailFees fees,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons) {
}
