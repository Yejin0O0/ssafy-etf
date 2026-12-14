package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ssafy.etf.support.MutableClock;

/**
 * 배치 수동 실행 요청 (Issue #240, data-pipeline.md 실행 방식과 일상 수집·동시 실행 방지). 요청 시점의 직전 거래일로 공통 실행 잠금을 잡고 바로
 * 돌아온다. 잠금을 못 얻으면 새 실행 없이 현재 실행 정보를 돌려준다. 날짜(2097년)는 가짜 값이다.
 */
class BatchRunRequestServiceTest {

	/** 2097-03-11(월) 10:00 KST. 직전 거래일은 2097-03-08(금)이다 */
	private static final Instant NOW = Instant.parse("2097-03-11T01:00:00Z");
	private static final LocalDate TARGET = LocalDate.of(2097, 3, 8);
	private static final OffsetDateTime NOW_KST = OffsetDateTime.of(2097, 3, 11, 10, 0, 0, 0, ZoneOffset.ofHours(9));

	private final BatchRunner runner = mock(BatchRunner.class);
	private final DailyCollectionService dailyCollectionService = mock(DailyCollectionService.class);
	private final InitialLoadService initialLoadService = mock(InitialLoadService.class);
	private final TradingCalendarService calendarService = mock(TradingCalendarService.class);
	private final BatchRunContext context = new BatchRunContext(mock(BatchRunLogService.class));

	private BatchRunRequestService service;

	@BeforeEach
	void setUp() {
		given(calendarService.calendar()).willReturn(new TradingCalendar(List.of()));
		service = new BatchRunRequestService(runner, dailyCollectionService, initialLoadService, calendarService,
			new MutableClock(NOW));
	}

	@Test
	@DisplayName("일상 수집 요청은 요청 시점의 직전 거래일로 잠금을 잡고 바로 접수 응답을 주며, 수집은 잠금을 가진 작업 안에서 돈다")
	void requestsDailyCollection() {
		ArgumentCaptor<BatchWork> work = ArgumentCaptor.forClass(BatchWork.class);
		given(runner.start(eq(BatchJob.DAILY_PUBLISH), eq(TARGET), work.capture()))
			.willReturn(new BatchStartResult.Started(new BatchRun(BatchJob.DAILY_PUBLISH, TARGET, NOW)));

		BatchRunRequestResponse response = service.requestDailyCollection();

		assertThat(response).isEqualTo(new BatchRunRequestResponse(true,
			new BatchRunResponse(BatchRunType.DAILY_COLLECTION, TARGET, NOW_KST)));
		verifyNoInteractions(dailyCollectionService);
		work.getValue().run(context);
		verify(dailyCollectionService).run(context, TARGET);
	}

	@Test
	@DisplayName("초기 적재 요청은 적재 시작일로 INITIAL_LOAD 잠금을 잡고 바로 접수 응답을 주며, 적재는 뒤에서 직전 거래일까지 돈다")
	void requestsInitialLoad() {
		LocalDate start = InitialLoadService.startDate(TARGET);
		ArgumentCaptor<BatchWork> work = ArgumentCaptor.forClass(BatchWork.class);
		given(runner.start(eq(BatchJob.INITIAL_LOAD), eq(start), work.capture()))
			.willReturn(new BatchStartResult.Started(new BatchRun(BatchJob.INITIAL_LOAD, start, NOW)));

		BatchRunRequestResponse response = service.requestInitialLoad();

		assertThat(response).isEqualTo(
			new BatchRunRequestResponse(true, new BatchRunResponse(BatchRunType.INITIAL_LOAD, start, NOW_KST)));
		verifyNoInteractions(initialLoadService);
		work.getValue().run(context);
		verify(initialLoadService).load(context, TARGET);
	}

	@Test
	@DisplayName("다른 실행이 잠금을 가지고 있으면 새 실행 없이 현재 실행 정보를 accepted=false로 돌려준다")
	void returnsRunningWhenLocked() {
		LocalDate start = InitialLoadService.startDate(TARGET);
		Instant startedAt = NOW.minusSeconds(60);
		given(runner.start(any(), any(), any()))
			.willReturn(new BatchStartResult.AlreadyRunning(new BatchRun(BatchJob.INITIAL_LOAD, start, startedAt)));

		BatchRunRequestResponse response = service.requestDailyCollection();

		assertThat(response).isEqualTo(new BatchRunRequestResponse(false,
			new BatchRunResponse(BatchRunType.INITIAL_LOAD, start, NOW_KST.minusMinutes(1))));
		verifyNoInteractions(dailyCollectionService, initialLoadService);
	}
}
