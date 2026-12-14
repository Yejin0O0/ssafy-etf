package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 공개본 전환(ADR 0030). 준비 테이블을 공개 테이블로 옮기고 공개 기준일을 바꾼다. SQL은 {@code mapper/DailyPublishMapper.xml}에 있다.
 * 옮기는 대상은 {@code etf_staging}에 있는 종목이다. 공개 테이블에서 행을 지우는 것은 {@link #deleteStagedHoldings()}뿐이다.
 */
@Mapper
public interface DailyPublishMapper {

	/** 공개 기준일. 공개본이 없으면 {@code null} */
	LocalDate findPublishedBaseDate();

	int countStaged();

	/** {@code etf_staging} → {@code etf}. 공개 테이블의 {@code created_at}은 처음 공개한 값을 유지한다 */
	int upsertEtf();

	/**
	 * 보수가 바뀐 종목마다 {@code etf_fee_change}에 한 건을 남긴다. {@link #upsertFee()}보다 먼저 부른다. 총보수·합성총보수·매매비용·세부 보수
	 * 항목을 비교하고 기준일만 바뀐 것은 변경이 아니다. 공개 테이블에 보수가 없던 종목은 이전 값을 {@code null}로 남긴다.
	 */
	int insertFeeChanges(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("now")
		LocalDateTime now);

	int upsertFee();

	int upsertCurrentPrice();

	/** {@code etf_staging}에 있는 종목의 공개 구성종목을 모두 지운다. 바로 뒤에 {@link #insertStagedHoldings()}로 다시 채운다 */
	int deleteStagedHoldings();

	int insertStagedHoldings();

	int upsertDistribution();

	int upsertRiskLevel();

	void upsertPublishState(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("now")
		LocalDateTime now);
}
