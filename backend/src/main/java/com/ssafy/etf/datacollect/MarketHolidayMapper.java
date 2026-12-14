package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;

/**
 * {@code market_holiday} 테이블. SQL은 {@code mapper/MarketHolidayMapper.xml}에 있다.
 */
@Mapper
public interface MarketHolidayMapper {

	/** 휴장일을 넣는다. 이미 있으면 이름만 바꾼다 */
	void upsert(MarketHoliday holiday);

	List<LocalDate> findAllDates();
}
