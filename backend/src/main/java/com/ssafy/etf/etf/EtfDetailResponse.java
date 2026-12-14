package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * ETF 상세의 공개 데이터 (MVP-D01·D02·D07). 회원별 데이터(관심 ETF 여부·평가)는 담지 않는다(공개 응답을 캐시할 수 있게).
 * 분류 태그는 원본 코드로 내려주고 화면 문구는 FE가 만든다.
 */
public record EtfDetailResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "운용사") String issuer,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "기초지수. KRX 지수명, 없으면 ETFro")
	String indexName,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "자산 유형 코드", allowableValues = {
		"STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER"}) String assetClass,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "투자 지역 코드", allowableValues = {
		"DOMESTIC", "US", "OTHER_OVERSEAS"}) String region,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "서비스 분류 테마. 없으면 [], 미확인은 null")
	List<String> themes,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "환헤지 여부. 국내는 null")
	Boolean currencyHedged,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "상장일") LocalDate listedDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"LISTED", "DELISTED"}) String listingStatus,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "상장폐지일. 모르면 null")
	LocalDate delistedOn,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDetailPrice price,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "기간 수익률. 상장폐지면 null")
	EtfDetailReturns returns,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, MissingReason> missingReasons) {
}
