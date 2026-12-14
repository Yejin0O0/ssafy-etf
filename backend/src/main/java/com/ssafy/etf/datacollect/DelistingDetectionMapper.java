package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 상장폐지 감지가 준비 테이블({@code etf_staging})의 상장 상태를 읽고 바꾼다. SQL은 {@code mapper/DelistingDetectionMapper.xml}에 있다.
 */
@Mapper
public interface DelistingDetectionMapper {

	List<EtfListingState> findStagingListingStates();

	/** 가장 늦은 {@code KRX_DAILY} {@code SUCCESS} 기준일. 지금 실행 중인 시도는 {@code RUNNING}이라 들어가지 않는다 */
	LocalDate findLatestDailySuccessDate();

	/** 처음 빠진 종목의 유예를 시작한다 */
	void startGrace(
		@Param("tickers")
		List<String> tickers,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("now")
		LocalDateTime now);

	/** 다시 나타난 유예 중인 종목의 유예를 지운다 */
	void clearGrace(
		@Param("tickers")
		List<String> tickers,
		@Param("now")
		LocalDateTime now);

	/** 상장폐지로 바꾸고 처음 빠진 거래일을 감지일로 옮긴다 */
	void markDelisted(
		@Param("tickers")
		List<String> tickers,
		@Param("now")
		LocalDateTime now);

	/** 상장으로 되돌리고 감지일·폐지일·유예를 지운다 */
	void relist(
		@Param("tickers")
		List<String> tickers,
		@Param("now")
		LocalDateTime now);
}
