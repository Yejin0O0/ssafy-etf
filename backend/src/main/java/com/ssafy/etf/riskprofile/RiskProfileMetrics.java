package com.ssafy.etf.riskprofile;

import java.time.LocalDate;

/**
 * 기간의 테스트 완료율과 공유 전환율 (MVP-T11 보충). 비율은 소수(0.45 = 45%)이고, 분모가 0이면 집계 불가로 null이다.
 */
public record RiskProfileMetrics(LocalDate from, LocalDate to, Completion completion,
	ShareConversion shareConversion) {

	/** 완료율 = 결과 도달 ÷ 테스트 시작 */
	public record Completion(long startCount, long reachedCount, Double rate) {

		static Completion of(long startCount, long reachedCount) {
			return new Completion(startCount, reachedCount, ratio(reachedCount, startCount));
		}
	}

	/** 공유 전환율. 전체와 유입 채널(share·copy)별이다 */
	public record ShareConversion(Conversion all, Conversion share, Conversion copy) {
	}

	/** 공유 전환율 = 진입 경로가 공유인 테스트 시작 ÷ 공유 화면 조회 */
	public record Conversion(long viewCount, long startCount, Double rate) {

		static Conversion of(long viewCount, long startCount) {
			return new Conversion(viewCount, startCount, ratio(startCount, viewCount));
		}
	}

	private static Double ratio(long numerator, long denominator) {
		return denominator == 0 ? null : (double)numerator / denominator;
	}
}
