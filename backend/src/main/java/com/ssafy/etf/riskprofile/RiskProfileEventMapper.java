package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;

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
}
