package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 상장폐지일 수집이 준비 테이블({@code etf_staging})에서 대상을 고르고 폐지일을 기록한다. SQL은 {@code mapper/DelistedDateMapper.xml}에 있다.
 */
@Mapper
public interface DelistedDateMapper {

	/**
	 * 폐지일을 찾을 종목. 상장폐지이고 폐지일이 비어 있으며 감지일이 {@code detectedSince} 이후(같은 날 포함)인 종목이다. 종목코드 순이다.
	 */
	List<String> findTickersToLookUp(
		@Param("detectedSince")
		LocalDate detectedSince);

	/** 상장폐지이고 폐지일이 빈 종목에만 기록한다. 바꾼 행 수를 돌려준다 */
	int recordDelistedOn(
		@Param("ticker")
		String ticker,
		@Param("delistedOn")
		LocalDate delistedOn,
		@Param("now")
		LocalDateTime now);
}
