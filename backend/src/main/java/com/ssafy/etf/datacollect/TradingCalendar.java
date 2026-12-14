package com.ssafy.etf.datacollect;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.Set;

/**
 * 국내 거래일 달력 (data-pipeline.md '휴장일'). 토·일요일과 {@code market_holiday}의 날짜를 뺀 날이 거래일이다.
 * <p>
 * 시각은 서버 시간대와 관계없이 한국 시각({@code Asia/Seoul})으로 본다. 수집 배치(목표 거래일)와 지연·카드 만료 판단(기대 기준일)이 같은 달력을 쓴다.
 */
public final class TradingCalendar {

	/** 거래일 계산의 기준 시간대 */
	public static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
	/** 거래일 이 시각에 기대 기준일이 바뀐다 */
	private static final LocalTime EXPECTED_BASE_DATE_UPDATE_TIME = LocalTime.of(13, 0);

	private final Set<LocalDate> holidays;

	/** @param holidays {@code market_holiday}의 날짜 */
	public TradingCalendar(Collection<LocalDate> holidays) {
		this.holidays = Set.copyOf(holidays);
	}

	public boolean isTradingDay(LocalDate date) {
		DayOfWeek day = date.getDayOfWeek();
		return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY && !holidays.contains(date);
	}

	/** {@code from}부터 {@code to}까지(양 끝 포함)에 {@code market_holiday}의 날짜가 하나라도 있는지 */
	public boolean hasHolidayBetween(LocalDate from, LocalDate to) {
		return holidays.stream().anyMatch(holiday -> !holiday.isBefore(from) && !holiday.isAfter(to));
	}

	/** {@code date} 바로 전 거래일. {@code date}가 거래일이 아니어도 그 전 거래일이다 */
	public LocalDate previousTradingDay(LocalDate date) {
		LocalDate previous = date.minusDays(1);
		while (!isTradingDay(previous)) {
			previous = previous.minusDays(1);
		}
		return previous;
	}

	/** 목표 거래일 T. 요청 시점(한국 날짜)의 직전 거래일이다 (data-pipeline.md '실행 방식과 일상 수집') */
	public LocalDate targetTradingDay(Instant now) {
		return previousTradingDay(now.atZone(KOREA).toLocalDate());
	}

	/**
	 * 기대 기준일. 한국 시각으로 가장 최근에 13:00이 지난 거래일을 D라 하면 D의 직전 거래일이다. 토·일요일과 휴장일에는 바뀌지 않고, 거래일 13:00 전에는 이전
	 * 값을 유지한다 (data-pipeline.md '데이터 유효기간'). 지연 판단에만 쓴다.
	 */
	public LocalDate expectedBaseDate(Instant now) {
		ZonedDateTime korea = now.atZone(KOREA);
		LocalDate today = korea.toLocalDate();
		LocalDate lastUpdated = isTradingDay(today) && !korea.toLocalTime().isBefore(EXPECTED_BASE_DATE_UPDATE_TIME)
			? today : previousTradingDay(today);
		return previousTradingDay(lastUpdated);
	}

	/** {@code older}가 {@code newer}보다 {@code days}거래일 이상 오래됐는지. 아주 오래된 날짜도 기준만큼만 센다 */
	public boolean isAtLeastTradingDaysOlder(LocalDate older, LocalDate newer, int days) {
		LocalDate date = newer;
		for (int counted = 0; counted < days; counted++) {
			if (!date.isAfter(older)) {
				return false;
			}
			date = previousTradingDay(date);
		}
		return true;
	}
}
