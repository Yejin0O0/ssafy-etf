package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/**
 * 시세 이력 초기 적재 (data-pipeline.md 초기 적재, Issue #225). 날짜와 휴장일은 가짜 값이다.
 */
class InitialLoadServiceTest {

	/** 첫 계산 기준일 T₀(수요일) */
	private static final LocalDate T0 = LocalDate.of(2099, 3, 11);
	/** 적재 시작일 T₀ − 1,106일 */
	private static final LocalDate START = T0.minusDays(1_106);
	/** 범위 안의 가짜 휴장일(월요일) */
	private static final LocalDate HOLIDAY = LocalDate.of(2099, 3, 2);

	private final KrxDailyPriceService priceService = mock(KrxDailyPriceService.class);
	private final KrxDailyPriceMapper mapper = mock(KrxDailyPriceMapper.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);
	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final BatchRunContext context = new BatchRunContext(logService);
	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final InitialLoadService service = new InitialLoadService(
		new KrxBackfillService(priceService, mapper, calendarService, runLogMapper), mapper, runLogMapper,
		calendarService);

	private final BatchAttempt parent = new BatchAttempt(BatchJob.INITIAL_LOAD, START,
		LocalDateTime.of(2099, 3, 12, 9, 0));

	private void calendarWith(Set<LocalDate> holidays) {
		when(calendarService.calendar()).thenReturn(new TradingCalendar(holidays));
		when(logService.start(BatchJob.INITIAL_LOAD, START)).thenReturn(parent);
	}

	/** 적재 전 성공 날짜, 적재 뒤 성공 날짜. ④ 날짜는 적재 전후 같다 */
	private void history(List<LocalDate> successBefore, List<LocalDate> successAfter,
		List<LocalDate> validationFailed) {
		when(mapper.findSuccessDates(any(), any())).thenReturn(successBefore, successAfter);
		when(mapper.findValidationFailedBackfillDates(any(), any())).thenReturn(validationFailed);
	}

	private BatchResult loggedResult() {
		ArgumentCaptor<BatchResult> result = ArgumentCaptor.forClass(BatchResult.class);
		verify(logService).finish(eq(parent), result.capture());
		return result.getValue();
	}

	@Test
	@DisplayName("적재 시작일은 T₀ − 1,106일이고, 대상은 그날부터 T₀까지의 거래일이다")
	void rangeIsTradingDaysFromStartToT0() {
		calendarWith(Set.of(HOLIDAY));

		List<LocalDate> days = service.tradingDays(T0);

		assertThat(InitialLoadService.startDate(T0)).isEqualTo(START);
		assertThat(days).isSorted().doesNotHaveDuplicates().doesNotContain(HOLIDAY).contains(T0);
		assertThat(days.getFirst()).isAfterOrEqualTo(START);
		TradingCalendar calendar = new TradingCalendar(Set.of(HOLIDAY));
		List<LocalDate> expected = START.datesUntil(T0.plusDays(1)).filter(calendar::isTradingDay).toList();
		assertThat(days).isEqualTo(expected);
	}

	@Test
	@DisplayName("범위 안의 거래일을 모두 오래된 순서로 KRX_BACKFILL로 받는다")
	void loadsEveryTradingDayOldestFirstAsBackfill() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		history(List.of(), days, List.of());

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		InOrder inOrder = inOrder(priceService);
		days.forEach(date -> inOrder.verify(priceService).collect(context, date, BatchJob.KRX_BACKFILL));
		verify(priceService, times(days.size())).collect(any(), any(), any());
		// KRX_DAILY는 부르지 않는다. 처음 보이는 종목을 준비 테이블에 넣지 않는 KRX_BACKFILL 경로만 탄다
		verify(priceService, never()).collect(any(), any(), eq(BatchJob.KRX_DAILY));
	}

	@Test
	@DisplayName("156번째 주간 종가 기준일(T₀ − 1,092일 이하의 마지막 거래일)이 긴 연휴에 걸려도 적재 대상에 들어간다")
	void rangeCoversOldestWeeklyCloseEvenAcrossLongHoliday() {
		// T₀ − 1,104일부터 T₀ − 1,092일까지 13일 연휴
		Set<LocalDate> holidays = new HashSet<>(T0.minusDays(1_104).datesUntil(T0.minusDays(1_091)).toList());
		holidays.add(HOLIDAY);
		calendarWith(holidays);
		TradingCalendar calendar = new TradingCalendar(holidays);
		LocalDate oldestWeeklyClose = calendar.previousTradingDay(T0.minusDays(1_091));

		List<LocalDate> days = service.tradingDays(T0);

		assertThat(oldestWeeklyClose).isBefore(T0.minusDays(1_104));
		assertThat(days).contains(oldestWeeklyClose);
	}

	@Test
	@DisplayName("KRX_DAILY·KRX_BACKFILL이 SUCCESS인 기준일과 ④ 검증 실패 KRX_BACKFILL 기준일은 호출하지 않는다")
	void skipsSucceededAndValidationFailedDates() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		List<LocalDate> succeeded = days.subList(0, days.size() - 2);
		LocalDate validationFailed = days.get(days.size() - 2);
		history(succeeded, days.stream().filter(date -> !date.equals(validationFailed)).toList(),
			List.of(validationFailed));

		service.load(context, T0);

		verify(priceService).collect(context, T0, BatchJob.KRX_BACKFILL);
		verifyNoMoreInteractions(priceService);
	}

	@Test
	@DisplayName("중간에 멈춘 뒤 다시 실행하면 남은 기준일만 적재한다")
	void resumesOnlyRemainingDates() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		int done = days.size() / 2;
		history(days.subList(0, done), days, List.of());

		service.load(context, T0);

		List<LocalDate> remaining = days.subList(done, days.size());
		InOrder inOrder = inOrder(priceService);
		remaining.forEach(date -> inOrder.verify(priceService).collect(context, date, BatchJob.KRX_BACKFILL));
		verify(priceService, times(remaining.size())).collect(any(), any(), any());
	}

	@Test
	@DisplayName("INITIAL_LOAD 한 행(base_date는 적재 시작일)에 거래일 수와 성공·실패 건수를 남기고, ④만 남으면 SUCCESS다")
	void recordsCountsOnInitialLoadRow() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		LocalDate validationFailed = days.get(3);
		List<LocalDate> after = new ArrayList<>(days);
		after.remove(validationFailed);
		history(List.of(), after, List.of(validationFailed));

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		verify(logService).start(BatchJob.INITIAL_LOAD, START);
		BatchResult result = loggedResult();
		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(result.totalCount()).isEqualTo(days.size());
		assertThat(result.successCount()).isEqualTo(days.size() - 1);
		assertThat(result.failCount()).isEqualTo(1);
		assertThat(result.errorMessage()).contains("④");
	}

	@Test
	@DisplayName("④가 아닌 실패 기준일이 남으면 INITIAL_LOAD는 FAILED다")
	void failsWhenNonValidationFailureRemains() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		List<LocalDate> after = new ArrayList<>(days);
		after.remove(days.get(5));
		after.remove(days.get(6));
		history(List.of(), after, List.of());

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.FAILED);
		BatchResult result = loggedResult();
		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.totalCount()).isEqualTo(days.size());
		assertThat(result.successCount()).isEqualTo(days.size() - 2);
		assertThat(result.failCount()).isEqualTo(2);
		assertThat(result.errorMessage()).isNotBlank();
	}

	@Test
	@DisplayName("적재 범위에 휴장일이 하나도 없으면 KRX를 부르지 않고 INITIAL_LOAD를 FAILED로 남긴다")
	void refusesWithoutHolidaysInRange() {
		// 범위 밖 휴장일만 있다
		calendarWith(Set.of(START.minusDays(30), T0.plusDays(30)));

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.FAILED);
		verifyNoInteractions(priceService);
		BatchResult result = loggedResult();
		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.errorMessage()).contains("휴장일");
	}

	private void previousSuccess(int total, int success, int fail) {
		when(runLogMapper.find(BatchJob.INITIAL_LOAD, START)).thenReturn(new BatchRunLog(BatchJob.INITIAL_LOAD, START,
			BatchStatus.SUCCESS, total, success, fail, null, null, 0, LocalDateTime.of(2099, 3, 12, 9, 0),
			LocalDateTime.of(2099, 3, 12, 9, 30), LocalDateTime.of(2099, 3, 12, 9, 30)));
	}

	@Test
	@DisplayName("같은 적재 시작일의 INITIAL_LOAD가 이미 SUCCESS이고 범위가 그대로면 그 행을 다시 열지 않고 KRX도 부르지 않는다")
	void keepsSucceededInitialLoadRow() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		history(days, days, List.of());
		previousSuccess(days.size(), days.size(), 0);

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		verify(logService, never()).start(any(), any());
		verifyNoInteractions(priceService);
	}

	@Test
	@DisplayName("SUCCESS 뒤에 휴장일을 고쳐 범위에 새 거래일이 생기면 그날을 받는다")
	void loadsNewTradingDayAfterSuccess() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		LocalDate reopened = days.get(10);
		List<LocalDate> before = days.stream().filter(date -> !date.equals(reopened)).toList();
		when(mapper.findSuccessDates(any(), any())).thenReturn(before, before, days);
		when(mapper.findValidationFailedBackfillDates(any(), any())).thenReturn(List.of());
		previousSuccess(days.size() - 1, days.size() - 1, 0);

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		verify(priceService).collect(context, reopened, BatchJob.KRX_BACKFILL);
		verifyNoMoreInteractions(priceService);
		assertThat(loggedResult().totalCount()).isEqualTo(days.size());
	}

	@Test
	@DisplayName("SUCCESS 뒤에 빠진 휴장일을 CSV에 더하면 다시 실행할 때 거래일 수와 ④ 일수를 새 범위로 고친다")
	void refreshesCountsWhenHolidayAdded() {
		calendarWith(Set.of(HOLIDAY));
		List<LocalDate> days = service.tradingDays(T0);
		history(days, days, List.of());
		// 휴장일을 더하기 전: 그날이 ④로 끝나 거래일 수와 실패 일수가 하나씩 많았다
		previousSuccess(days.size() + 1, days.size(), 1);

		BatchStatus status = service.load(context, T0);

		assertThat(status).isEqualTo(BatchStatus.SUCCESS);
		verifyNoInteractions(priceService);
		BatchResult result = loggedResult();
		assertThat(result.totalCount()).isEqualTo(days.size());
		assertThat(result.failCount()).isZero();
	}
}
