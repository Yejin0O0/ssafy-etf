package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 분배금 영역 (MVP-D06·D07). 지급 내역은 DB에 쌓인 누적 내역에서 지급기준일 최신순 12건이고, 없으면 빈 목록이다.
 * 지급 주기는 {@code etf.distribution_frequency} 코드 그대로이며 null은 정보 미확인이다.
 * 최근 12개월 분배율은 비율(소수)이고 null은 미확인, 0은 0이다.
 * 상장폐지 ETF는 값과 기준일을 모두 비운다. {@code delayed}는 그 종목의 ETFro 마지막 성공 수집일이 기대 기준일보다
 * 1거래일 이상 늦은지다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record EtfDetailDistributions(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "지급 주기 코드", allowableValues = {
		"MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL", "NONE", "UNDETERMINED"}) String frequency,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true,
		description = "최근 12개월 분배율(소수). 예: 0.0345") BigDecimal rate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<EtfDistributionPayment> payments,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "ETFro 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDataSource source,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "ETFro 수집 지연") boolean delayed) {
// @formatter:on
}
