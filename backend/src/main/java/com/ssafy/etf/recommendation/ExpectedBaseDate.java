package com.ssafy.etf.recommendation;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * 기대 기준일과 거래일 수 (data-pipeline.md '데이터 유효기간'). AI 추천 카드의 데이터 만료 판단에 쓴다 (MVP-L06, ADR 0028).
 * <p>
 * 휴장일 달력({@code market_holiday})이 아직 없어 월~금을 거래일로 본다. 휴장일이 생기면 {@link #isTradingDay}만 바꾼다.
 */
final class ExpectedBaseDate {

	private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
	/** 거래일 이 시각에 기대 기준일이 바뀐다 */
	private static final LocalTime UPDATE_TIME = LocalTime.of(13, 0);

	private ExpectedBaseDate() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * 한국 시각으로 가장 최근에 13:00이 지난 거래일을 D라 하면 D의 직전 거래일이다. 토·일요일에는 바뀌지 않고, 거래일 13:00 전에는 이전 값을 유지한다.
	 */
	static LocalDate at(Instant now) {
		ZonedDateTime korea = now.atZone(KOREA);
		LocalDate today = korea.toLocalDate();
		LocalDate lastUpdated = isTradingDay(today) && !korea.toLocalTime().isBefore(UPDATE_TIME) ? today
			: previousTradingDay(today);
		return previousTradingDay(lastUpdated);
	}

	/** {@code older}가 {@code newer}보다 {@code days}거래일 이상 오래됐는지. 아주 오래된 날짜도 기준만큼만 센다 */
	static boolean isAtLeastTradingDaysOlder(LocalDate older, LocalDate newer, int days) {
		LocalDate date = newer;
		for (int counted = 0; counted < days; counted++) {
			if (!date.isAfter(older)) {
				return false;
			}
			date = previousTradingDay(date);
		}
		return true;
	}

	private static LocalDate previousTradingDay(LocalDate date) {
		LocalDate previous = date.minusDays(1);
		while (!isTradingDay(previous)) {
			previous = previous.minusDays(1);
		}
		return previous;
	}

	private static boolean isTradingDay(LocalDate date) {
		return date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY;
	}
}
