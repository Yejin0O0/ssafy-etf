package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 비교 후보 ETF 조회 (CMP-03). SQL은 {@code mapper/CompareCandidatesMapper.xml}에 있다. 공개 테이블만 읽는다. */
@Mapper
interface CompareCandidatesMapper {

	/** 종목코드가 대소문자까지 같은 ETF. 상장폐지 ETF도 읽는다. 없으면 {@code null} */
	CompareBaseRow findBase(String ticker);

	/**
	 * 지수명이 공백 정리 뒤 글자까지 같은 상장 ETF를 순자산총액 큰 순으로 최대 {@code limit}개. 자기 자신과 추종 배수가 다른 ETF는 뺀다.
	 *
	 * @param krx {@code true}면 KRX 지수명끼리, 아니면 ETFro 지수명끼리 비교한다
	 */
	List<SameIndexCandidateRow> findSameIndex(
		@Param("ticker")
		String ticker,
		@Param("yieldMultiple")
		BigDecimal yieldMultiple,
		@Param("krx")
		boolean krx,
		@Param("indexName")
		String indexName,
		@Param("limit")
		int limit);

	/** 현금·파생 행을 뺀 순위 순 상위 {@code limit}개 종목 */
	List<CompareTopHoldingRow> findTopHoldings(
		@Param("ticker")
		String ticker,
		@Param("limit")
		int limit);

	/**
	 * 자기 자신을 뺀 추종 배수가 같은 상장 ETF마다 현금·파생 행을 뺀 상위 {@code limit}개 종목 중 code가 {@code codes}에 든 행.
	 * {@code codes}는 비어 있지 않아야 한다.
	 */
	List<HoldingOverlapRow> findHoldingOverlaps(
		@Param("ticker")
		String ticker,
		@Param("yieldMultiple")
		BigDecimal yieldMultiple,
		@Param("codes")
		List<String> codes,
		@Param("limit")
		int limit);
}
