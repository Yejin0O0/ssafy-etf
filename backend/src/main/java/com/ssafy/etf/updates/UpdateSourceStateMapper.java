package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 출처별 마지막 성공 수집. 성공한 실행만 갱신한다. SQL은 {@code UpdateSourceStateMapper.xml}에 있다.
 */
@Mapper
public interface UpdateSourceStateMapper {

	/** 없으면 {@code null}이다(그 출처의 첫 수집) */
	UpdateSourceState find(
		@Param("source")
		UpdateSource source);

	void upsert(
		@Param("source")
		UpdateSource source,
		@Param("lastSuccessAt")
		LocalDateTime lastSuccessAt,
		@Param("lastSuccessDate")
		LocalDate lastSuccessDate);
}
