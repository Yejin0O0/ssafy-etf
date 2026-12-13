package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 한 실행이 시작한 수집 이력 행 하나. 같은 (작업, 기준일)을 다시 실행하면 같은 행을 쓰므로, 시작 시각으로 이번 시도를 가른다.
 * heartbeat·종료·예외 기록은 이 시도가 시작한 {@code RUNNING} 행에만 닿는다.
 *
 * @param startedAt UTC 벽시계 시각(마이크로초). {@code batch_run_log.started_at}에 저장한 값과 같다
 */
public record BatchAttempt(BatchJob job, LocalDate baseDate, LocalDateTime startedAt) {
}
