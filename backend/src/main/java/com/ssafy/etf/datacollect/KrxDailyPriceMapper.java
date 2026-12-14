package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * KRX 일별 시세 저장과 그에 딸린 준비 테이블·수집 이력 조회. SQL은 {@code mapper/KrxDailyPriceMapper.xml}에 있다.
 */
@Mapper
public interface KrxDailyPriceMapper {

	/** 그 기준일의 시세 행을 모두 지운다. 같은 트랜잭션에서 이번 검증을 통과한 행으로 다시 쓴다 */
	void deletePrices(
		@Param("baseDate")
		LocalDate baseDate);

	/** (종목코드, 기준일)로 upsert한다. 같은 기준일을 다시 받아도 행이 늘지 않는다 */
	void upsertPrices(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("rows")
		List<KrxPriceRow> rows,
		@Param("now")
		LocalDateTime now);

	/** 준비 테이블의 모든 종목과 KRX 이름 */
	List<EtfStagingKrxName> findStagingKrxNames();

	/** KRX 목록에 처음 나온 종목을 상장 상태로 준비 테이블에 넣는다 */
	void insertStaging(
		@Param("row")
		KrxPriceRow row,
		@Param("now")
		LocalDateTime now);

	/** 종목명·KRX 기초지수명만 바꾼다 */
	void updateStagingKrxNames(
		@Param("row")
		KrxPriceRow row,
		@Param("now")
		LocalDateTime now);

	/** 그 (작업, 기준일)의 실패 종목을 모두 지운다. 다시 실행한 결과만 남기기 위해서다 */
	void deleteFailedItems(
		@Param("job")
		BatchJob job,
		@Param("baseDate")
		LocalDate baseDate);

	/** 기간 안에서 {@code KRX_BACKFILL}이 ④ 검증 실패로 끝난 기준일. 다시 받아도 결과가 같아 누락분 채우기가 건너뛴다 */
	List<LocalDate> findValidationFailedBackfillDates(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);

	/** 그 기준일의 KRX 성공 이력({@code KRX_DAILY} 먼저, 없으면 {@code KRX_BACKFILL})이 받은 행 수. 없으면 {@code null} */
	Integer findSuccessTotalCount(
		@Param("baseDate")
		LocalDate baseDate);

	/** 기간 안에서 {@code KRX_DAILY} 또는 {@code KRX_BACKFILL}이 성공한 기준일 */
	List<LocalDate> findSuccessDates(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);
}
