package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code batch_failed_item} 테이블. SQL은 {@code mapper/BatchFailedItemMapper.xml}에 있다.
 */
@Mapper
public interface BatchFailedItemMapper {

	/** 실패 종목을 남긴다. 같은 종목이 다시 실패하면 실패 유형·사유만 바꾼다 */
	void upsert(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("ticker")
		String ticker,
		@Param("errorType")
		BatchErrorType errorType,
		@Param("errorMessage")
		String errorMessage,
		@Param("now")
		LocalDateTime now);

	/** 다시 받아 성공한 종목의 행을 지운다 */
	void delete(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("ticker")
		String ticker);

	/** 종목코드 순이다 */
	List<BatchFailedItem> findAll(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate);
}
