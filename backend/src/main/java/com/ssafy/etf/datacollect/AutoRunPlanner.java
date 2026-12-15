package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 자동 실행이 정시마다 무엇을 할지 작업별 이력으로 정한다 (data-pipeline.md 재시도·작업 상태와 복구, Issue #268).
 * <ul>
 *   <li>목표 거래일 공개({@code DAILY_PUBLISH})가 성공했으면 KRX·ETFro 자동 재시도를 멈춘다. {@code EMBEDDING}이 성공하지 않았으면 임베딩만
 *       다시 돈다. 실패한 종목만 다시 부르므로 배포 뒤 첫 실행처럼 임베딩 호출이 몰린 날도 남은 정시에 나눠 처리한다.</li>
 *   <li>T와 누락분 채우기 기간(직전 20거래일)에 KRX ③ 인증·요청 오류 이력이 남아 있으면 KRX 작업(누락분 포함)을 시작하지 않는다. 담당자가 키를
 *       고친 뒤 수동 갱신으로 복구한다(PR #218 리뷰).</li>
 *   <li>목표 거래일의 KRX·ETFro가 ④ 검증 실패로 {@code FAILED}면 다시 받아도 같으므로 자동 재시도하지 않는다.</li>
 *   <li>임베딩이 임베딩 API ③ 인증·요청 오류로 {@code FAILED}면 임베딩도 자동으로 다시 돌지 않는다(PR #271 리뷰).</li>
 *   <li>목표 거래일의 ETFro가 ③ 인증·요청 오류로 {@code FAILED}여도 자동 재시도하지 않는다. 담당자가 키를 고친 뒤 수동 갱신한다(재시도 표 ③, PR #271
 *       리뷰).</li>
 *   <li>그 밖(② 미반영, ETFro {@code PARTIAL}, ① 일시적 호출 실패, 서버 종료로 중단)은 일상 수집을 다시 시작한다. 성공한 작업은 일상 수집이
 *       건너뛴다.</li>
 * </ul>
 */
@Component
public class AutoRunPlanner {

	private static final Logger log = LoggerFactory.getLogger(AutoRunPlanner.class);

	/** 이번 정시에 할 일 */
	public enum Plan {
		/** 일상 수집을 시작하고, 공개되면 임베딩까지 돈다 */
		COLLECT,
		/** 공개는 끝났고 임베딩만 다시 돈다 */
		EMBEDDING_ONLY,
		/** 아무것도 시작하지 않는다 */
		SKIP
	}

	private final BatchRunLogMapper runLogMapper;

	public AutoRunPlanner(BatchRunLogMapper runLogMapper) {
		this.runLogMapper = runLogMapper;
	}

	/**
	 * @param target 목표 거래일 T
	 */
	public Plan plan(LocalDate target, TradingCalendar calendar) {
		if (hasStatus(BatchJob.DAILY_PUBLISH, target, BatchStatus.SUCCESS)) {
			if (failedWith(BatchJob.EMBEDDING, target, BatchErrorType.AUTH_REQUEST)) {
				log.warn("임베딩 API ③ 인증·요청 오류로 끝나 자동 재시도하지 않는다. 키를 고친 뒤 수동 갱신한다: target={}", target);
				return Plan.SKIP;
			}
			return hasStatus(BatchJob.EMBEDDING, target, BatchStatus.SUCCESS) ? Plan.SKIP : Plan.EMBEDDING_ONLY;
		}
		if (runLogMapper.existsKrxAuthFailureBetween(backfillStart(target, calendar), target)) {
			log.warn("KRX ③ 인증·요청 오류 이력이 남아 자동 실행을 건너뛴다. 키를 고친 뒤 수동 갱신한다: target={}", target);
			return Plan.SKIP;
		}
		if (failedWith(BatchJob.KRX_DAILY, target, BatchErrorType.VALIDATION)
			|| failedWith(BatchJob.ETFRO_DAILY, target, BatchErrorType.VALIDATION)) {
			log.warn("목표 거래일이 ④ 검증 실패로 끝나 자동 재시도하지 않는다: target={}", target);
			return Plan.SKIP;
		}
		if (failedWith(BatchJob.ETFRO_DAILY, target, BatchErrorType.AUTH_REQUEST)) {
			log.warn("ETFro ③ 인증·요청 오류로 끝나 자동 재시도하지 않는다. 키를 고친 뒤 수동 갱신한다: target={}", target);
			return Plan.SKIP;
		}
		return Plan.COLLECT;
	}

	/** 누락분 채우기 기간의 첫날. T를 뺀 직전 20거래일 중 가장 오래된 날이다 */
	private static LocalDate backfillStart(LocalDate target, TradingCalendar calendar) {
		LocalDate date = target;
		for (int i = 0; i < KrxBackfillService.WINDOW_TRADING_DAYS; i++) {
			date = calendar.previousTradingDay(date);
		}
		return date;
	}

	private boolean hasStatus(BatchJob job, LocalDate baseDate, BatchStatus status) {
		BatchRunLog runLog = runLogMapper.find(job, baseDate);
		return runLog != null && runLog.status() == status;
	}

	private boolean failedWith(BatchJob job, LocalDate baseDate, BatchErrorType errorType) {
		BatchRunLog runLog = runLogMapper.find(job, baseDate);
		return runLog != null && runLog.status() == BatchStatus.FAILED && runLog.errorType() == errorType;
	}
}
