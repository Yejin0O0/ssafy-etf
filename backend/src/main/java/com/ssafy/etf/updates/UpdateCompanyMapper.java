package com.ssafy.etf.updates;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 기업 연결표({@code update_company}). SQL은 {@code UpdateCompanyMapper.xml}에 있다.
 */
@Mapper
public interface UpdateCompanyMapper {

	List<UpdateCompany> findByMarket(
		@Param("market")
		CompanyMarket market);

	/** 대상 기업. id 순이다 */
	List<UpdateCompany> findTargets(
		@Param("market")
		CompanyMarket market);

	/** 거슬러 받기가 남은 대상 기업. id 순이다 */
	List<UpdateCompany> findBackfillTargets(
		@Param("market")
		CompanyMarket market);

	/** (시장, 키)로 넣거나 이름·식별자·동기화 시각만 바꾼다. 대상·거슬러 받기 플래그는 건드리지 않는다 */
	void upsertAll(
		@Param("entries")
		List<UpdateCompanyEntry> entries,
		@Param("syncedAt")
		LocalDateTime syncedAt);

	void updateFlags(
		@Param("ids")
		List<Long> ids,
		@Param("isTarget")
		boolean isTarget,
		@Param("needsBackfill")
		boolean needsBackfill);

	void clearBackfill(
		@Param("id")
		long id);

	void clearBackfillByMarket(
		@Param("market")
		CompanyMarket market);
}
