package com.ssafy.etf.riskprofile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 기간의 테스트 완료율과 공유 전환율 (MVP-T11 보충). 비율은 소수(0.45 = 45%)로 소수 넷째 자리에서 반올림하고,
 * 분모가 0이면 집계 불가로 null이다.
 */
public record RiskProfileMetricsResponse(LocalDate from, LocalDate to, RiskProfileCompletionResponse completion,
	RiskProfileShareConversionResponse shareConversion) {

	private static final String RATE = "비율(소수, 0.4500 = 45%). 소수 넷째 자리에서 반올림한다. 분모가 0이면 집계 불가로 null";

	/** 완료율 = 결과 도달 ÷ 테스트 시작 */
	public record RiskProfileCompletionResponse(long startCount, long reachedCount,
		@Schema(nullable = true, description = RATE, example = "0.7500") BigDecimal rate) {

		static RiskProfileCompletionResponse of(long startCount, long reachedCount) {
			return new RiskProfileCompletionResponse(startCount, reachedCount, ratio(reachedCount, startCount));
		}
	}

	/** 공유 전환율. 전체와 유입 채널(share·copy)별이다 */
	public record RiskProfileShareConversionResponse(RiskProfileConversionResponse all,
		RiskProfileConversionResponse share, RiskProfileConversionResponse copy) {
	}

	/** 공유 전환율 = 진입 경로가 공유인 테스트 시작 ÷ 공유 화면 조회 */
	public record RiskProfileConversionResponse(long viewCount, long startCount,
		@Schema(nullable = true, description = RATE, example = "0.3750") BigDecimal rate) {

		static RiskProfileConversionResponse of(long viewCount, long startCount) {
			return new RiskProfileConversionResponse(viewCount, startCount, ratio(startCount, viewCount));
		}
	}

	private static BigDecimal ratio(long numerator, long denominator) {
		return denominator == 0 ? null
			: BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), 4, RoundingMode.HALF_UP);
	}
}
