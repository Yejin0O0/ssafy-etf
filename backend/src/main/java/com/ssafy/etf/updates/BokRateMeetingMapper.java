package com.ssafy.etf.updates;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 금통위 결정회의 일정 시드 (data-pipeline.md 'ETF 소식 수집'). SQL은 {@code BokRateMeetingMapper.xml}에 있다.
 */
@Mapper
public interface BokRateMeetingMapper {

	/** 결정일 순 */
	List<BokRateMeeting> findAll();

	/** 시드를 넣는다. 이미 있는 결정일은 시드에 결정문 링크가 있을 때만 그 링크로 바꾼다 */
	void upsertAll(
		@Param("meetings")
		List<BokRateMeeting> meetings);
}
