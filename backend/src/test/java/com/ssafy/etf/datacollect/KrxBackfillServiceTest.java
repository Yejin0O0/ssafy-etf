package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * 최근 20거래일 안의 빠진 KRX 날짜를 오래된 순서로 채운다 (data-pipeline.md 누락분 채우기, Issue #215). 날짜는 가짜 값이다.
 */
class KrxBackfillServiceTest {

	/** 목표 거래일 T(수요일) */
	private static final LocalDate TARGET = LocalDate.of(2099, 3, 11);
	/** 가짜 휴장일(월요일) */
	private static final LocalDate HOLIDAY = LocalDate.of(2099, 3, 2);

	private final KrxDailyPriceService priceService = mock(KrxDailyPriceService.class);
	private final KrxDailyPriceMapper mapper = mock(KrxDailyPriceMapper.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);
	private final KrxBackfillService service = new KrxBackfillService(priceService, mapper, calendarService);
	private final BatchRunContext context = new BatchRunContext(mock(BatchRunLogService.class));

	@BeforeEach
	void setUp() {
		when(calendarService.calendar()).thenReturn(new TradingCalendar(Set.of(HOLIDAY)));
	}

	@Test
	@DisplayName("대상은 목표 거래일을 뺀 직전 20거래일이고, 주말·휴장일은 대상이 아니다")
	void coversOnlyTwentyTradingDaysBeforeTarget() {
		List<LocalDate> window = service.window(TARGET);

		assertThat(window).hasSize(20).doesNotContain(TARGET, HOLIDAY).isSorted();
		assertThat(window.getLast()).isEqualTo(LocalDate.of(2099, 3, 10));
		// 3월 10일부터 거꾸로 세면 휴장일·주말을 건너 2월 10일이 20번째 거래일이다
		assertThat(window.getFirst()).isEqualTo(LocalDate.of(2099, 2, 10));
	}

	@Test
	@DisplayName("빈 날짜를 오래된 순서로 KRX_BACKFILL로 채운다")
	void fillsMissingDatesOldestFirst() {
		List<LocalDate> window = service.window(TARGET);
		when(mapper.findSuccessDates(window.getFirst(), window.getLast())).thenReturn(List.of());

		List<LocalDate> filled = service.fillMissing(context, TARGET);

		assertThat(filled).isEqualTo(window);
		InOrder inOrder = inOrder(priceService);
		window.forEach(date -> inOrder.verify(priceService).collect(context, date, BatchJob.KRX_BACKFILL));
		verify(priceService, never()).collect(any(), eq(TARGET), any());
	}

	@Test
	@DisplayName("④ 검증 실패로 끝난 KRX_BACKFILL 기준일은 다시 받아도 결과가 같아 자동으로 부르지 않는다")
	void skipsValidationFailedBackfillDates() {
		List<LocalDate> window = service.window(TARGET);
		when(mapper.findSuccessDates(window.getFirst(), window.getLast())).thenReturn(window.subList(0, 19));
		when(mapper.findValidationFailedBackfillDates(window.getFirst(), window.getLast()))
			.thenReturn(List.of(window.get(19)));

		assertThat(service.fillMissing(context, TARGET)).isEmpty();
		verifyNoInteractions(priceService);
	}

	@Test
	@DisplayName("KRX_DAILY 또는 KRX_BACKFILL이 이미 SUCCESS인 기준일은 건너뛴다")
	void skipsSuccessfulBaseDates() {
		List<LocalDate> window = service.window(TARGET);
		List<LocalDate> done = new ArrayList<>(window.subList(0, 18));
		when(mapper.findSuccessDates(window.getFirst(), window.getLast())).thenReturn(done);

		List<LocalDate> filled = service.fillMissing(context, TARGET);

		assertThat(filled).containsExactly(window.get(18), window.get(19));
		verify(priceService, times(2)).collect(eq(context), any(), eq(BatchJob.KRX_BACKFILL));
	}
}
