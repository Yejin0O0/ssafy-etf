package com.ssafy.etf.datacollect;

import java.time.Instant;
import java.time.LocalDate;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code batch_run_log} 테이블. SQL은 {@code mapper/BatchRunLogMapper.xml}에 있다.
 */
@Mapper
public interface BatchRunLogMapper {

	/** (작업, 기준일) 행을 RUNNING으로 만든다. 이미 있으면 같은 행을 다시 시작하고 이전 결과를 지운다 */
	void start(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("now")
		Instant now);

	/** 바꾼 행 수. 시작 기록이 없으면 0이다 */
	int finish(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("result")
		BatchResult result,
		@Param("now")
		Instant now);

	/** RUNNING 행의 heartbeat를 갱신한다. 단일 인스턴스라 RUNNING 행은 모두 지금 실행 중인 작업이다 */
	int touchHeartbeat(Instant now);

	/** RUNNING 행을 모두 FAILED로 바꾸고 사유를 남긴다 */
	int failRunning(
		@Param("reason")
		String reason,
		@Param("now")
		Instant now);

	BatchRunLog find(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate);
}
