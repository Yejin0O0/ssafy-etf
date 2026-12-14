package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * 배치 상태 조회 (data-pipeline.md 실행 방식과 일상 수집·작업 상태와 복구·데이터 유효기간, Issue #240).
 * <ul>
 *   <li>목표 거래일은 지금 일상 수집을 요청하면 받을 날(요청 시점의 직전 거래일)이다.</li>
 *   <li>개별 작업 상태와 공개({@code DAILY_PUBLISH})·임베딩 상태를 따로 준다. 공개 기록이 없으면 대기 중이다.</li>
 *   <li>지연은 공개 기준일이 기대 기준일보다 이를 때다. 작업 상태를 지연으로 덮지 않는다.</li>
 * </ul>
 */
@Service
public class BatchStatusService {

	static final List<BatchJob> COLLECTION_JOBS = List.of(BatchJob.KRX_DAILY, BatchJob.ETFRO_DAILY, BatchJob.RISK_CALC);

	private final BatchRunner runner;
	private final BatchRunLogMapper runLogMapper;
	private final DailyPublishMapper publishMapper;
	private final TradingCalendarService calendarService;
	private final Clock clock;

	public BatchStatusService(BatchRunner runner, BatchRunLogMapper runLogMapper, DailyPublishMapper publishMapper,
		TradingCalendarService calendarService, Clock clock) {
		this.runner = runner;
		this.runLogMapper = runLogMapper;
		this.publishMapper = publishMapper;
		this.calendarService = calendarService;
		this.clock = clock;
	}

	public BatchStatusResponse status() {
		Instant now = clock.instant();
		TradingCalendar calendar = calendarService.calendar();
		LocalDate target = calendar.targetTradingDay(now);
		LocalDate expected = calendar.expectedBaseDate(now);
		LocalDate published = publishMapper.findPublishedBaseDate();
		boolean delayed = published == null || published.isBefore(expected);
		BatchRunResponse running = runner.running().map(BatchRunResponse::of).orElse(null);
		List<BatchJobStatusResponse> jobs = COLLECTION_JOBS.stream().map(job -> job(job, target)).toList();
		return new BatchStatusResponse(target, expected, published, delayed, running, jobs,
			job(BatchJob.DAILY_PUBLISH, target), job(BatchJob.EMBEDDING, target),
			job(BatchJob.INITIAL_LOAD, InitialLoadService.startDate(target)));
	}

	private BatchJobStatusResponse job(BatchJob job, LocalDate baseDate) {
		return BatchJobStatusResponse.of(job, baseDate, runLogMapper.find(job, baseDate));
	}
}
