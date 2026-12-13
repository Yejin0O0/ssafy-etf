package com.ssafy.etf.datacollect;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 공통 실행 잠금을 가진 실행 하나. 이미 실행 중일 때 돌려주는 '현재 실행 정보'다.
 *
 * @param job 실행 요청의 대표 작업. 일상 수집처럼 여러 작업을 차례로 도는 실행도 하나로 적는다
 * @param baseDate 목표 거래일(초기 적재는 적재 시작일)
 */
public record BatchRun(BatchJob job, LocalDate baseDate, Instant startedAt) {
}
