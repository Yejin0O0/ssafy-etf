package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 공개본 전환 (Issue #231, ADR 0030, data-pipeline.md 성공 기준·저장 방식). 같은 목표 거래일의 {@code KRX_DAILY}·{@code ETFRO_DAILY}·
 * {@code RISK_CALC}가 모두 {@code SUCCESS}일 때만 {@link DailyPublishWriter}로 공개하고 {@code DAILY_PUBLISH}에 남긴다.
 * <ul>
 *   <li>공개 조건을 채우지 못하면 {@code DAILY_PUBLISH}를 시작하지 않는다(기록 없음은 대기 중이다).</li>
 *   <li>이미 공개한 목표 거래일과 공개 기준일보다 이른 목표 거래일은 공개하지 않는다. 지난 날짜로 현재 시세를 되돌리지 않는다.</li>
 *   <li>공개 트랜잭션이 실패하면 마지막 공개본이 그대로이고 {@code DAILY_PUBLISH}를 {@code FAILED}로 남긴다.</li>
 * </ul>
 * 수집 → 계산 → 공개를 한 실행으로 묶는 일은 호출하는 쪽(수동 API·자동 실행)이 한다.
 */
@Service
public class DailyPublishService {

	private static final Logger log = LoggerFactory.getLogger(DailyPublishService.class);

	/** 공개 조건. 같은 목표 거래일에 모두 SUCCESS여야 한다. KRX 누락분 채우기는 들어가지 않는다 */
	static final List<BatchJob> REQUIRED_JOBS = List.of(BatchJob.KRX_DAILY, BatchJob.ETFRO_DAILY, BatchJob.RISK_CALC);

	private final DailyPublishWriter writer;
	private final DailyPublishMapper mapper;
	private final BatchRunLogMapper runLogMapper;

	public DailyPublishService(DailyPublishWriter writer, DailyPublishMapper mapper, BatchRunLogMapper runLogMapper) {
		this.writer = writer;
		this.mapper = mapper;
		this.runLogMapper = runLogMapper;
	}

	public enum Outcome {
		/** 공개했다 */
		PUBLISHED,
		/** 세 작업 중 성공하지 않은 것이 있다. 마지막 공개본을 유지한다 */
		NOT_READY,
		/** 이 목표 거래일은 이미 공개했다 */
		ALREADY_PUBLISHED,
		/** 목표 거래일이 공개 기준일보다 이르다 */
		OUTDATED,
		/** 공개 트랜잭션이 실패해 마지막 공개본을 유지한다 */
		FAILED
	}

	public Outcome publish(BatchRunContext context, LocalDate targetBaseDate) {
		if (succeeded(BatchJob.DAILY_PUBLISH, targetBaseDate)) {
			return Outcome.ALREADY_PUBLISHED;
		}
		List<BatchJob> notSucceeded = REQUIRED_JOBS.stream().filter(job -> !succeeded(job, targetBaseDate)).toList();
		if (!notSucceeded.isEmpty()) {
			log.info("공개 조건을 채우지 못해 공개하지 않는다: targetBaseDate={}, notSucceeded={}", targetBaseDate,
				notSucceeded);
			return Outcome.NOT_READY;
		}
		LocalDate published = mapper.findPublishedBaseDate();
		if (published != null && published.isAfter(targetBaseDate)) {
			log.warn("목표 거래일이 공개 기준일보다 일러 공개하지 않는다: targetBaseDate={}, publishedBaseDate={}",
				targetBaseDate, published);
			return Outcome.OUTDATED;
		}
		BatchAttempt attempt = context.start(BatchJob.DAILY_PUBLISH, targetBaseDate);
		try {
			int staged = writer.publish(context, attempt, targetBaseDate);
			log.info("공개본을 바꿨다: targetBaseDate={}, stagedCount={}", targetBaseDate, staged);
			return Outcome.PUBLISHED;
		} catch (RuntimeException e) {
			// 예외 메시지에는 DB가 넣은 원본 값(종목코드·종목명·수치)이 있을 수 있어 예외 종류만 남긴다
			log.error("공개 실패, 마지막 공개본을 유지한다: targetBaseDate={}, cause={}", targetBaseDate,
				e.getClass().getSimpleName());
			try {
				context.finish(attempt, BatchResult.failed(null, "공개 실패: " + e.getClass().getSimpleName()));
			} catch (RuntimeException recordFailure) {
				// FAILED를 남기지 못해도 공개 실패의 원인을 잃지 않는다. 열린 시도는 실행 예외 처리가 FAILED로 남긴다
				recordFailure.addSuppressed(e);
				throw recordFailure;
			}
			return Outcome.FAILED;
		}
	}

	private boolean succeeded(BatchJob job, LocalDate baseDate) {
		BatchRunLog runLog = runLogMapper.find(job, baseDate);
		return runLog != null && runLog.status() == BatchStatus.SUCCESS;
	}
}
