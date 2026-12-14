package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 준비 테이블 {@code etf_current_price_staging}의 종가 스냅샷(ADR 0030). SQL은 {@code mapper/ClosingPriceSnapshotMapper.xml}에 있다.
 */
@Mapper
public interface ClosingPriceSnapshotMapper {

	/**
	 * {@code etf_staging}의 종목마다 목표 거래일 이하의 가장 최근 시세 행으로 종가 스냅샷을 upsert한다. 시세 행이 없는 종목은 건너뛴다.
	 *
	 * @return 영향받은 행 수(MySQL upsert 규칙: 새 행 1, 바뀐 행 2, 그대로인 행 0)
	 */
	int upsertFromLatestPrice(
		@Param("targetBaseDate")
		LocalDate targetBaseDate);

	/**
	 * 다시 만든 결과에 없는 행(준비 종목이 아니거나 목표 거래일 이하 시세 행이 없는 종목)을 지운다.
	 *
	 * @return 지운 행 수
	 */
	int deleteOutsideSnapshot(
		@Param("targetBaseDate")
		LocalDate targetBaseDate);
}
