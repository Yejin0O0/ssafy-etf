package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.session.ResultHandler;

/**
 * 위험 수준 계산이 읽고 쓰는 테이블 (risk-level.md 1-1, Issue #230). SQL은 {@code mapper/RiskLevelMapper.xml}에 있다. 결과는 준비 테이블
 * {@code etf_risk_level_staging}에만 쓴다(ADR 0030).
 */
@Mapper
public interface RiskLevelMapper {

	/** 준비 테이블의 상장 종목과 자산 분류 대체 기준에 쓰는 분류 값 */
	List<RiskTarget> findTargets();

	/**
	 * 기간 안의 KRX 실제 종가({@code etf_price_daily})를 한 행씩 {@code handler}에 넘긴다. 전 종목 3년치라 목록으로 돌려주지 않는다. 종가
	 * 미갱신으로 유지한 값은 이 테이블에 없다
	 */
	void findCloses(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to, ResultHandler<DailyClose> handler);

	/** 종목별 첫 등장일(KRX 시세 행이 처음 저장된 날). {@code to} 이후 행은 보지 않는다 */
	List<DailyClose> findFirstAppearances(
		@Param("to")
		LocalDate to);

	/** {@code KRX_DAILY} 또는 {@code KRX_BACKFILL}이 성공했고 종목코드를 알 수 없어 제외한 행이 0개인 날 */
	List<LocalDate> findObservableDates(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);

	/** 기간 안에 KRX 검증에서 제외해 ④로 남은 (기준일, 종목코드). 종가 칸은 비어 있다 */
	List<DailyClose> findValidationExclusions(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);

	/** 준비 테이블에 계산 결과를 upsert한다 */
	void upsertStaging(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("results")
		List<RiskLevelResult> results);

	/**
	 * 종목 하나의 기준일 값. 조회마다 쓰는 칸만 채운다.
	 *
	 * @param close 종가. 첫 등장일·④ 조회는 {@code null}
	 */
	record DailyClose(String ticker, LocalDate baseDate, Long close) {
	}
}
