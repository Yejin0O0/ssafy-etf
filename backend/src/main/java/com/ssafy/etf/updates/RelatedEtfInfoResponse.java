package com.ssafy.etf.updates;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 관련 ETF 정보 (UPD-05 보충 '관련 ETF 정보'). 상단 카드·전체 소식·내 관심 ETF 소식·소식 상세에 같은 규칙으로 쓴다. 기준금리 결정은 두지 않는다.
 *
 * @param etf INTEREST_HOLDING은 비중이 가장 큰 관심 ETF, ETF는 그 소식의 ETF. HOLDING_ETF_COUNT는 null
 * @param weight INTEREST_HOLDING만. 그 관심 ETF 안 기업 비중(소수, 0.072 = 7.2%)
 * @param interestEtfCount INTEREST_HOLDING만. 그 기업 비중이 5% 이상인 상장 중인 관심 ETF 수
 * @param holdingEtfCount 기업 공시만. 담은 ETF 수
 * @param isInterestEtf ETF만. 내 관심 ETF인지. 비회원은 false
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record RelatedEtfInfoResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "종류")
	RelatedEtfInfoType type,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "ETF. INTEREST_HOLDING은 비중이 가장 큰 관심 ETF, ETF는 그 소식의 ETF")
	UpdateEtfResponse etf,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "INTEREST_HOLDING만. 그 관심 ETF 안 기업 비중(소수)")
	BigDecimal weight,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "INTEREST_HOLDING만. 그 기업 비중이 5% 이상인 상장 중인 관심 ETF 수")
	Integer interestEtfCount,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "기업 공시만. 그 기업 비중이 5% 이상인 상장 중인 국내 ETF 수(담은 ETF 수)")
	Integer holdingEtfCount,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "ETF만. 내 관심 ETF인지. 비회원은 false")
	Boolean isInterestEtf) {
// @formatter:on
}
