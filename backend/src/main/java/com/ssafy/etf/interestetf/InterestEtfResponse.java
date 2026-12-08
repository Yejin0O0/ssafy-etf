package com.ssafy.etf.interestetf;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 관심 ETF 추가 결과.
 *
 * @param ticker 종목코드. 앞자리 0을 보존한 6자리 문자열
 * @param addedAt 찜한 시각(KST). 이미 찜한 ETF면 처음 찜한 시각이다
 */
public record InterestEtfResponse(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "005930") String ticker,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) OffsetDateTime addedAt) {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	static InterestEtfResponse from(InterestEtf interestEtf) {
		return new InterestEtfResponse(interestEtf.ticker(), interestEtf.addedAt().atOffset(KST));
	}
}
