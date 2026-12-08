package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 일반 목록과 공개 기준일 조회. SQL은 {@code mapper/EtfListMapper.xml}에 있다. 상장폐지 ETF는 읽지 않는다. */
@Mapper
public interface EtfListMapper {

	List<EtfListRow> findPage(
		@Param("sort")
		EtfListSort sort,
		@Param("offset")
		long offset,
		@Param("limit")
		int limit);

	long countListed();

	LocalDate findPublishedBaseDate();
}
