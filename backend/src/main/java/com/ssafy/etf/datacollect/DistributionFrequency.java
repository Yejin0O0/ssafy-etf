package com.ssafy.etf.datacollect;

import java.time.LocalDate;

/**
 * 분배 주기 (MVP-D06). 코드는 ERD 7절 {@code distribution_frequency}와 같다. 정보 미확인은 값이 아니라 {@code null}이다.
 */
public enum DistributionFrequency {

	MONTHLY("월"),
	QUARTERLY("분기"),
	SEMI_ANNUAL("반기"),
	ANNUAL("연"),
	NONE("없음"),
	UNDETERMINED("판단 불가");

	/** 이 기간보다 짧게 상장된 ETF는 지급 횟수로 주기를 판단하지 않는다 */
	private static final int MIN_LISTED_MONTHS = 12;

	private final String label;

	DistributionFrequency(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	/**
	 * MVP-D06 판단 순서대로 분배 주기를 정한다.
	 * <ol>
	 * <li>지급 횟수나 상장일이 없으면(음수 횟수 포함) {@code null}(정보 미확인)</li>
	 * <li>상장 12개월 미만이면 판단 불가</li>
	 * <li>최근 12개월 지급 횟수: 10회 이상 월 / 3~5회 분기 / 2회 반기 / 1회 연 / 0회 없음 / 6~9회 판단 불가</li>
	 * </ol>
	 *
	 * @param listedDate 상장일(ETFro {@code listed_date})
	 * @param ttmPayCount 최근 12개월 지급 횟수(ETFro {@code distributions.ttm_pay_count})
	 * @param baseDate 판단 기준일
	 */
	public static DistributionFrequency decide(LocalDate listedDate, Integer ttmPayCount, LocalDate baseDate) {
		if (listedDate == null || ttmPayCount == null || ttmPayCount < 0) {
			return null;
		}
		if (listedDate.plusMonths(MIN_LISTED_MONTHS).isAfter(baseDate)) {
			return UNDETERMINED;
		}
		if (ttmPayCount >= 10) {
			return MONTHLY;
		}
		if (ttmPayCount >= 6) {
			return UNDETERMINED;
		}
		if (ttmPayCount >= 3) {
			return QUARTERLY;
		}
		return switch (ttmPayCount) {
			case 2 -> SEMI_ANNUAL;
			case 1 -> ANNUAL;
			default -> NONE;
		};
	}
}
