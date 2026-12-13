package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 지표 이벤트 테이블. SQL은 {@code mapper/RiskProfileEventMapper.xml}에 있다.
 */
@Mapper
public interface RiskProfileEventMapper {

	/** 같은 시도의 같은 이벤트가 이미 있으면 아무것도 하지 않는다 */
	void insert(
		@Param("event")
		RiskProfileEvent event,
		@Param("createdAt")
		LocalDateTime createdAt);

	/** 제출한 시도인지. 응답 로그에 그 시도 ID가 있는지 본다 */
	boolean existsResponseLog(String attemptId);

	boolean existsEtf(String etfTicker);

	/** 시각 범위 [start, end)의 시작·결과 도달·공유 화면 조회를 종류·진입 경로·유입 채널로 센다 */
	List<RiskProfileEventCount> countMetricEvents(
		@Param("start")
		LocalDateTime start,
		@Param("end")
		LocalDateTime end);

	/** 시각이 {@code cutoff} 이하인 시도 ID 없는 이벤트를 {@code limit}건까지 지운다 */
	int deleteRepeatableEventsBefore(
		@Param("cutoff")
		LocalDateTime cutoff,
		@Param("limit")
		int limit);
}
