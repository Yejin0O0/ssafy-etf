package com.ssafy.etf.datacollect;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 준비 테이블 {@code etf_staging}의 기본 속성 칼럼(ADR 0030). SQL은 {@code mapper/EtfStagingBaseAttributeMapper.xml}에 있다.
 */
@Mapper
public interface EtfStagingBaseAttributeMapper {

	/** 준비 테이블에 종목이 없으면 {@code null} */
	EtfStagingKrxNames findKrxNames(
		@Param("ticker")
		String ticker);

	/** ETFro 기본 속성·분류 원본·분류 값·분배 주기를 덮어쓴다. 바뀐 행 수를 돌려준다 */
	int updateBaseAttributes(
		@Param("ticker")
		String ticker,
		@Param("product")
		EtfroProduct product,
		@Param("classification")
		EtfClassification classification,
		@Param("themesJson")
		String themesJson,
		@Param("distributionFrequency")
		DistributionFrequency distributionFrequency,
		@Param("now")
		LocalDateTime now);

	/** 저장된 분류 원본과 KRX 이름. 준비 테이블에 종목이 없으면 {@code null} */
	EtfClassificationSource findClassificationSource(
		@Param("ticker")
		String ticker);

	/** 분류 값만 덮어쓴다. 바뀐 행 수를 돌려준다 */
	int updateClassification(
		@Param("ticker")
		String ticker,
		@Param("classification")
		EtfClassification classification,
		@Param("themesJson")
		String themesJson,
		@Param("now")
		LocalDateTime now);
}
