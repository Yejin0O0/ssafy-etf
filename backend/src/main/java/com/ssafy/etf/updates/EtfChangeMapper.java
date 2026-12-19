package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * ETF 자체 변화 감지와 기초지수·이름 변경 이력 (data-pipeline.md 'ETF 소식 수집', Issue #350). 공개 트랜잭션 안에서 부른다. SQL은
 * {@code EtfChangeMapper.xml}에 있다. 감지 select는 준비 테이블을 공개 테이블로 옮기기 전에 부른다.
 */
@Mapper
public interface EtfChangeMapper {

	/** 공개본이 이미 있는지. 없으면 이번이 기준본(첫 공개)이다 */
	boolean hasPublishState();

	List<EtfChangeRows.Info> findInfoPairs();

	List<EtfChangeRows.Listing> findNewListings();

	List<EtfChangeRows.Delisting> findNewDelistings();

	/** 공개 테이블에서 상장폐지인데 준비 테이블에서 상장으로 되돌린 종목 */
	List<String> findRelisted();

	List<EtfChangeRows.Distribution> findNewDistributions();

	/** 같은 트랜잭션에서 남긴 그 기준일의 보수 변경 중 이전 값이 있는 것. 보수 변경 기록 뒤에 부른다 */
	List<EtfChangeRows.FeeChange> findFeeChanges(
		@Param("baseDate")
		LocalDate baseDate);

	void insertInfoChange(
		@Param("ticker")
		String ticker,
		@Param("baseDate")
		LocalDate baseDate,
		@Param("field")
		EtfInfoField field,
		@Param("beforeValue")
		String beforeValue,
		@Param("afterValue")
		String afterValue,
		@Param("now")
		LocalDateTime now);
}
