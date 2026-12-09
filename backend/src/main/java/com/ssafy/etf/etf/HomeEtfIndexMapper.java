package com.ssafy.etf.etf;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 홈 INDEX별 대표 후보 조회. SQL은 {@code mapper/HomeEtfIndexMapper.xml}에 있다. */
@Mapper
public interface HomeEtfIndexMapper {

	/**
	 * 홈 INDEX 조건에 맞는 상장 ETF를 순자산총액 내림차순(같으면 종목코드순)으로 읽는다. 순자산총액이 결측이면 후보가 아니다.
	 */
	List<HomeEtfIndexCandidate> findCandidates(
		@Param("homeIndex")
		HomeIndex homeIndex,
		@Param("limit")
		int limit);
}
