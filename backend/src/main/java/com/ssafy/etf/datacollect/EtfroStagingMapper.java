package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.etf.datacollect.EtfroProductDetail.Distribution;
import com.ssafy.etf.datacollect.EtfroProductDetail.Fee;
import com.ssafy.etf.datacollect.EtfroProductDetail.Holding;
import com.ssafy.etf.datacollect.EtfroProductDetail.TopHolding;

/**
 * ETFro 수집이 쓰는 준비 테이블과 상위 10종목 스냅샷, 수집 대상 조회. SQL은 {@code mapper/EtfroStagingMapper.xml}에 있다.
 */
@Mapper
public interface EtfroStagingMapper {

	/** ETFro 대상 수. 준비 테이블의 상장 종목이다(상장폐지 종목은 뺀다) */
	int countTargets();

	/**
	 * 이번에 호출할 종목. ETFro 대상 중 그 목표 거래일에 저장한 적이 없고({@code etfro_last_success_date}가 목표 거래일이 아님), 그 목표 거래일에
	 * ④로 기록되지 않은 종목이다. 종목코드 순이다.
	 */
	List<String> findTickersToCall(
		@Param("baseDate")
		LocalDate baseDate);

	void upsertFee(
		@Param("ticker")
		String ticker,
		@Param("fee")
		Fee fee,
		@Param("components")
		String components,
		@Param("asOf")
		LocalDate asOf);

	void deleteHoldings(
		@Param("ticker")
		String ticker);

	void insertHoldings(
		@Param("ticker")
		String ticker,
		@Param("holdings")
		List<Holding> holdings);

	void deleteTopSnapshot(
		@Param("ticker")
		String ticker,
		@Param("baseDate")
		LocalDate baseDate);

	void insertTopSnapshot(
		@Param("ticker")
		String ticker,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("holdings")
		List<TopHolding> holdings);

	List<Distribution> findDistributions(
		@Param("ticker")
		String ticker);

	void upsertDistribution(
		@Param("ticker")
		String ticker,
		@Param("distribution")
		Distribution distribution,
		@Param("now")
		LocalDateTime now);

	/** 바꾼 행 수를 돌려준다(종목이 없으면 0) */
	int markSuccess(
		@Param("ticker")
		String ticker,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("holdingsAsOf")
		LocalDate holdingsAsOf,
		@Param("now")
		LocalDateTime now);
}
