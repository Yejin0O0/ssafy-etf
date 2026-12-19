package com.ssafy.etf.updates;

import java.time.LocalDateTime;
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

	/**
	 * 결정문 링크를 나중에 채운 결정일의 기준금리 소식 원문 링크를 그 링크로 바꾼다. 소식은 다시 수집해도 새로 쓰지 않으므로(UNIQUE) 따로 맞춘다.
	 *
	 * @return 바꾼 소식 수
	 */
	int syncStatementUrls(
		@Param("now")
		LocalDateTime now);
}
