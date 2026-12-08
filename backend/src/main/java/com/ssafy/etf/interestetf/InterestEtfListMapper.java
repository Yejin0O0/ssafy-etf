package com.ssafy.etf.interestetf;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 관심 ETF 목록과 공개 기준일 조회. */
@Mapper
public interface InterestEtfListMapper {

	List<InterestEtfListRow> findByMember(
		@Param("memberId")
		long memberId,
		@Param("limit")
		int limit);

	LocalDate findPublishedBaseDate();
}
