package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code batch_run_log} 테이블. SQL은 {@code mapper/BatchRunLogMapper.xml}에 있다. 시각은 UTC 벽시계 값({@link LocalDateTime})으로
 * 주고받는다. JDBC 연결 시간대와 무관하게 UTC로 저장하기 위해서다(data-pipeline.md 시간대).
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
		LocalDateTime now);

	/** 시도가 시작한 RUNNING 행만 끝낸다. 바꾼 행 수를 돌려준다(그런 행이 없으면 0) */
	int finish(
		@Param("attempt")
		BatchAttempt attempt,
		@Param("result")
		BatchResult result,
		@Param("now")
		LocalDateTime now);

	/** 시도가 시작한 RUNNING 행의 heartbeat를 갱신한다 */
	int touchHeartbeat(
		@Param("attempt")
		BatchAttempt attempt,
		@Param("now")
		LocalDateTime now);

	/** 시도가 시작한 RUNNING 행을 FAILED로 바꾸고 사유를 남긴다 */
	int fail(
		@Param("attempt")
		BatchAttempt attempt,
		@Param("reason")
		String reason,
		@Param("now")
		LocalDateTime now);

	/** 서버 시작 때만 쓴다. 이전 프로세스가 남긴 RUNNING 행을 모두 FAILED로 바꾼다 */
	int failAllRunning(
		@Param("reason")
		String reason,
		@Param("now")
		LocalDateTime now);

	BatchRunLog find(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate);

	/**
	 * 기간 안에 ③ 인증·요청 오류로 {@code FAILED}인 KRX 수집({@code KRX_DAILY}·{@code KRX_BACKFILL}) 이력이 있는지 본다. 자동 실행은 이 이력이 남은
	 * 동안 KRX 작업을 시작하지 않는다(data-pipeline.md 재시도, Issue #268)
	 */
	boolean existsKrxAuthFailureBetween(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);
}
